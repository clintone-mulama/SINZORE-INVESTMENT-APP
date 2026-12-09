package com.example.network

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import okhttp3.Interceptor
import okhttp3.Response
import java.util.concurrent.TimeUnit

/**
 * OkHttp Interceptor providing automatic Firebase ID Token caching, pre-warming, and 401 refresh handling.
 */
class AuthInterceptor(
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance()
) : Interceptor {

    private data class CachedAuthToken(
        val uid: String,
        val token: String,
        val expiresAtMillis: Long
    )

    @Volatile
    private var cachedAuthToken: CachedAuthToken? = null

    private fun toExpiryMillis(expirationTimestamp: Long): Long {
        if (expirationTimestamp <= 0L) {
            return System.currentTimeMillis() + 45 * 60 * 1000L
        }
        return if (expirationTimestamp < 10_000_000_000L) {
            expirationTimestamp * 1000L
        } else {
            expirationTimestamp
        }
    }

    private fun getValidCachedToken(uid: String): String? {
        val cached = cachedAuthToken ?: return null
        return if (cached.uid == uid && System.currentTimeMillis() < cached.expiresAtMillis - 120_000L) {
            cached.token
        } else {
            null
        }
    }

    /**
     * Non-blocking token warm-up called on Dashboard load or payment dialog open.
     */
    fun preWarmToken() {
        val currentUser = firebaseAuth.currentUser ?: return
        if (getValidCachedToken(currentUser.uid) != null) return
        currentUser.getIdToken(false).addOnSuccessListener { result ->
            val token = result?.token
            if (!token.isNullOrEmpty()) {
                cachedAuthToken = CachedAuthToken(
                    uid = currentUser.uid,
                    token = token,
                    expiresAtMillis = toExpiryMillis(result.expirationTimestamp)
                )
            }
        }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val currentUser = firebaseAuth.currentUser

        var token: String? = null
        if (currentUser != null) {
            token = getValidCachedToken(currentUser.uid)
            if (token == null) {
                try {
                    val task = currentUser.getIdToken(false)
                    val tokenResult = Tasks.await(task, 10, TimeUnit.SECONDS)
                    token = tokenResult?.token
                    if (!token.isNullOrEmpty()) {
                        cachedAuthToken = CachedAuthToken(
                            uid = currentUser.uid,
                            token = token,
                            expiresAtMillis = toExpiryMillis(tokenResult.expirationTimestamp)
                        )
                    }
                } catch (_: Exception) {
                    // Ignore transient token fetch errors
                }
            }
        }

        val requestBuilder = originalRequest.newBuilder()
        if (!token.isNullOrEmpty()) {
            requestBuilder.header("Authorization", "Bearer $token")
        }

        var response = chain.proceed(requestBuilder.build())

        // Handle 401 Unauthorized by forcing a token refresh and retrying once
        if (response.code == 401 && currentUser != null) {
            cachedAuthToken = null
            response.close()
            try {
                val refreshTask = currentUser.getIdToken(true)
                val refreshTokenResult = Tasks.await(refreshTask, 10, TimeUnit.SECONDS)
                val refreshedToken = refreshTokenResult?.token
                if (!refreshedToken.isNullOrEmpty()) {
                    cachedAuthToken = CachedAuthToken(
                        uid = currentUser.uid,
                        token = refreshedToken,
                        expiresAtMillis = toExpiryMillis(refreshTokenResult.expirationTimestamp)
                    )
                    val retryRequest = originalRequest.newBuilder()
                        .header("Authorization", "Bearer $refreshedToken")
                        .build()
                    response = chain.proceed(retryRequest)
                }
            } catch (_: Exception) {
                // Refresh failed
            }
        }

        return response
    }
}
