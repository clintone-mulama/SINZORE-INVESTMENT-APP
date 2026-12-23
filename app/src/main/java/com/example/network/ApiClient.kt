package com.example.network

import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {

    private val DEFAULT_BASE_URL: String = BuildConfig.API_BASE_URL.let { url ->
        if (url.endsWith("/")) url else "$url/"
    }
    private const val WARMUP_COOLDOWN_MS = 30_000L

    @Volatile
    private var currentBaseUrl: String = DEFAULT_BASE_URL

    @Volatile
    private var retrofitInstance: Retrofit? = null

    @Volatile
    private var lastWarmUpAtMs: Long = 0L

    private val authInterceptor = AuthInterceptor()

    fun setBaseUrl(url: String) {
        val formattedUrl = if (url.endsWith("/")) url else "$url/"
        if (currentBaseUrl != formattedUrl) {
            currentBaseUrl = formattedUrl
            synchronized(this) {
                retrofitInstance = null
            }
        }
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            redactHeader("Authorization")
            redactHeader("Cookie")
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        }

        OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
            .addInterceptor(authInterceptor)
            .addInterceptor(RetryInterceptor(maxRetries = 3, initialDelayMs = 500L))
            .addInterceptor(loggingInterceptor)
            .build()
    }

    val apiService: ApiService
        get() {
            return retrofitInstance?.create(ApiService::class.java) ?: synchronized(this) {
                retrofitInstance?.create(ApiService::class.java) ?: Retrofit.Builder()
                    .baseUrl(currentBaseUrl)
                    .client(okHttpClient)
                    .addConverterFactory(MoshiConverterFactory.create(moshi))
                    .build()
                    .also { retrofitInstance = it }
                    .create(ApiService::class.java)
            }
        }

    /**
     * Best-effort non-blocking pre-warm for Firebase ID token, HTTPS keep-alive socket,
     * backend instance wake-up, and Daraja OAuth cache before user submits M-Pesa STK Push.
     */
    suspend fun warmUp(force: Boolean = false) {
        authInterceptor.preWarmToken()
        val now = System.currentTimeMillis()
        if (!force && now - lastWarmUpAtMs < WARMUP_COOLDOWN_MS) return
        lastWarmUpAtMs = now
        withContext(Dispatchers.IO) {
            try {
                apiService.warmUp("1")
            } catch (_: Exception) {
                // Best-effort warm-up only
            }
        }
    }
}