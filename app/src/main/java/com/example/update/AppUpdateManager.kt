package com.example.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.BuildConfig
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

private const val CONFIG_COLLECTION = "config"
private const val APP_RELEASE_DOCUMENT = "app_release"
private const val UPDATES_DIR_NAME = "updates"
private const val UPDATE_APK_FILE_NAME = "sinzore-update.apk"
private const val UPDATE_APK_TEMP_FILE_NAME = "sinzore-update.apk.part"
private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
private const val BUFFER_SIZE_BYTES = 8 * 1024
private const val MAX_APK_SIZE_BYTES = 250L * 1024L * 1024L

data class AppReleaseInfo(
    val latestVersionCode: Long,
    val latestVersionName: String,
    val apkDownloadUrl: String,
    val releaseNotes: String,
    val forceUpdate: Boolean
)

sealed interface AppUpdateState {
    data object Hidden : AppUpdateState

    data class UpdateAvailable(
        val release: AppReleaseInfo
    ) : AppUpdateState

    data class Downloading(
        val release: AppReleaseInfo,
        val progressPercent: Int?,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateState

    data class NeedsInstallPermission(
        val release: AppReleaseInfo,
        val apkFile: File,
        val messageResId: Int = R.string.update_permission_prompt
    ) : AppUpdateState

    data class ReadyToInstall(
        val release: AppReleaseInfo,
        val apkFile: File,
        val errorResId: Int? = null
    ) : AppUpdateState

    data class Error(
        val release: AppReleaseInfo,
        val messageResId: Int
    ) : AppUpdateState
}

/**
 * Self-contained in-app updater backed by Firestore (`config/app_release`) and direct
 * HTTPS APK releases (e.g., GitHub Releases).
 */
class AppUpdateManager(
    context: Context,
    private val firestoreProvider: () -> FirebaseFirestore = { FirebaseFirestore.getInstance() },
    private val httpClientProvider: () -> OkHttpClient = { createDefaultUpdateHttpClient() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
) {
    private val appContext = context.applicationContext
    private val httpClient: OkHttpClient by lazy { httpClientProvider() }
    private val hasCheckedThisLaunch = AtomicBoolean(false)
    private var downloadJob: Job? = null

    private val _state = MutableStateFlow<AppUpdateState>(AppUpdateState.Hidden)
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    fun checkForUpdateOnce() {
        if (!hasCheckedThisLaunch.compareAndSet(false, true)) return

        scope.launch {
            try {
                val release = fetchRemoteRelease() ?: return@launch
                val currentVersionCode = getCurrentVersionCode(appContext)
                if (release.latestVersionCode > currentVersionCode &&
                    isValidHttpsUpdateUrl(release.apkDownloadUrl)
                ) {
                    _state.value = AppUpdateState.UpdateAvailable(release)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Fail silently when offline, unauthenticated, or when config/app_release does not exist.
            }
        }
    }

    fun startDownload() {
        val release = currentRelease() ?: return
        if (_state.value is AppUpdateState.Downloading) return
        if (!isValidHttpsUpdateUrl(release.apkDownloadUrl)) {
            _state.value = AppUpdateState.Error(release, R.string.update_error_download)
            return
        }

        downloadJob?.cancel()
        _state.value = AppUpdateState.Downloading(
            release = release,
            progressPercent = 0,
            downloadedBytes = 0L,
            totalBytes = -1L
        )

        downloadJob = scope.launch {
            try {
                val apkFile = downloadApkToCache(release)
                if (canRequestPackageInstalls(appContext)) {
                    _state.value = AppUpdateState.ReadyToInstall(release = release, apkFile = apkFile)
                    val launched = launchApkInstaller(apkFile)
                    if (!launched) {
                        _state.value = AppUpdateState.ReadyToInstall(
                            release = release,
                            apkFile = apkFile,
                            errorResId = R.string.update_error_installer
                        )
                    }
                } else {
                    _state.value = AppUpdateState.NeedsInstallPermission(
                        release = release,
                        apkFile = apkFile
                    )
                    val openedSettings = openUnknownSourcesSettings()
                    if (!openedSettings) {
                        _state.value = AppUpdateState.NeedsInstallPermission(
                            release = release,
                            apkFile = apkFile,
                            messageResId = R.string.update_error_settings
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: InvalidApkException) {
                _state.value = AppUpdateState.Error(release, R.string.update_error_invalid_apk)
            } catch (_: Exception) {
                _state.value = AppUpdateState.Error(release, R.string.update_error_download)
            }
        }
    }

    fun onInstallActionClicked() {
        when (val current = _state.value) {
            is AppUpdateState.NeedsInstallPermission -> {
                if (canRequestPackageInstalls(appContext)) {
                    _state.value = AppUpdateState.ReadyToInstall(current.release, current.apkFile)
                    val launched = launchApkInstaller(current.apkFile)
                    if (!launched) {
                        _state.value = AppUpdateState.ReadyToInstall(
                            release = current.release,
                            apkFile = current.apkFile,
                            errorResId = R.string.update_error_installer
                        )
                    }
                } else {
                    val opened = openUnknownSourcesSettings()
                    if (!opened) {
                        _state.value = current.copy(messageResId = R.string.update_error_settings)
                    }
                }
            }
            is AppUpdateState.ReadyToInstall -> {
                if (!current.apkFile.exists()) {
                    startDownload()
                    return
                }
                if (!canRequestPackageInstalls(appContext)) {
                    _state.value = AppUpdateState.NeedsInstallPermission(
                        release = current.release,
                        apkFile = current.apkFile
                    )
                    return
                }
                val launched = launchApkInstaller(current.apkFile)
                if (!launched) {
                    _state.value = current.copy(errorResId = R.string.update_error_installer)
                }
            }
            else -> Unit
        }
    }

    fun onAppResumed() {
        val current = _state.value
        if (current is AppUpdateState.NeedsInstallPermission &&
            canRequestPackageInstalls(appContext)
        ) {
            _state.value = AppUpdateState.ReadyToInstall(
                release = current.release,
                apkFile = current.apkFile
            )
        }
    }

    fun dismiss() {
        val current = _state.value
        val release = currentRelease() ?: return
        if (release.forceUpdate || current is AppUpdateState.Downloading) return
        _state.value = AppUpdateState.Hidden
    }

    private fun currentRelease(): AppReleaseInfo? = when (val s = _state.value) {
        AppUpdateState.Hidden -> null
        is AppUpdateState.UpdateAvailable -> s.release
        is AppUpdateState.Downloading -> s.release
        is AppUpdateState.NeedsInstallPermission -> s.release
        is AppUpdateState.ReadyToInstall -> s.release
        is AppUpdateState.Error -> s.release
    }

    private suspend fun fetchRemoteRelease(): AppReleaseInfo? = withContext(Dispatchers.IO) {
        val snapshot = firestoreProvider()
            .collection(CONFIG_COLLECTION)
            .document(APP_RELEASE_DOCUMENT)
            .get()
            .await()

        if (!snapshot.exists()) return@withContext null

        val latestVersionCode = (snapshot.get("latestVersionCode") as? Number)?.toLong() ?: 0L
        val rawVersionName = (snapshot.get("latestVersionName") as? String)?.trim().orEmpty()
        val apkDownloadUrl = (snapshot.get("apkDownloadUrl") as? String)?.trim().orEmpty()
        val rawNotes = (snapshot.get("releaseNotes") as? String)?.trim().orEmpty()
        val forceUpdate = snapshot.getBoolean("forceUpdate") ?: false

        if (latestVersionCode <= 0L || apkDownloadUrl.isEmpty()) return@withContext null

        AppReleaseInfo(
            latestVersionCode = latestVersionCode,
            latestVersionName = rawVersionName.ifEmpty { latestVersionCode.toString() },
            apkDownloadUrl = apkDownloadUrl,
            releaseNotes = rawNotes.ifEmpty { appContext.getString(R.string.update_default_notes) },
            forceUpdate = forceUpdate
        )
    }

    private suspend fun downloadApkToCache(release: AppReleaseInfo): File = withContext(Dispatchers.IO) {
        val updatesDir = File(appContext.cacheDir, UPDATES_DIR_NAME)
        if (!updatesDir.exists() && !updatesDir.mkdirs()) {
            throw IOException("Unable to create update cache directory.")
        }

        val finalApkFile = resolveConfinedFile(updatesDir, UPDATE_APK_FILE_NAME)
        val tempApkFile = resolveConfinedFile(updatesDir, UPDATE_APK_TEMP_FILE_NAME)

        if (finalApkFile.exists()) finalApkFile.delete()
        if (tempApkFile.exists()) tempApkFile.delete()

        val request = Request.Builder()
            .url(release.apkDownloadUrl)
            .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Unexpected response code: ${response.code}")
                }
                if (!isValidHttpsUpdateUrl(response.request.url.toString())) {
                    throw SecurityException("Blocked unsafe redirect target.")
                }

                val body = response.body ?: throw IOException("Empty download response.")
                val contentLength = body.contentLength()
                if (contentLength > MAX_APK_SIZE_BYTES) {
                    throw InvalidApkException()
                }

                var downloadedBytes = 0L
                var lastReportedPercent = -1

                body.byteStream().use { input ->
                    FileOutputStream(tempApkFile).use { output ->
                        val buffer = ByteArray(BUFFER_SIZE_BYTES)
                        while (true) {
                            val bytesRead = input.read(buffer)
                            if (bytesRead == -1) break

                            downloadedBytes += bytesRead
                            if (downloadedBytes > MAX_APK_SIZE_BYTES) {
                                throw InvalidApkException()
                            }

                            output.write(buffer, 0, bytesRead)

                            if (contentLength > 0L) {
                                val percent = ((downloadedBytes * 100L) / contentLength)
                                    .toInt()
                                    .coerceIn(0, 100)
                                if (percent != lastReportedPercent) {
                                    lastReportedPercent = percent
                                    _state.value = AppUpdateState.Downloading(
                                        release = release,
                                        progressPercent = percent,
                                        downloadedBytes = downloadedBytes,
                                        totalBytes = contentLength
                                    )
                                }
                            } else if (lastReportedPercent != -2) {
                                lastReportedPercent = -2
                                _state.value = AppUpdateState.Downloading(
                                    release = release,
                                    progressPercent = null,
                                    downloadedBytes = downloadedBytes,
                                    totalBytes = -1L
                                )
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (!tempApkFile.exists() || tempApkFile.length() < 4L || !hasZipMagicHeader(tempApkFile)) {
                throw InvalidApkException()
            }

            if (finalApkFile.exists()) finalApkFile.delete()
            if (!tempApkFile.renameTo(finalApkFile)) {
                tempApkFile.copyTo(finalApkFile, overwrite = true)
                tempApkFile.delete()
            }

            finalApkFile
        } catch (ex: Throwable) {
            if (tempApkFile.exists()) tempApkFile.delete()
            throw ex
        }
    }

    private fun openUnknownSourcesSettings(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        return try {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${appContext.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun launchApkInstaller(apkFile: File): Boolean {
        return try {
            val authority = "${appContext.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(appContext, authority, apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(installIntent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private class InvalidApkException : IOException("Invalid APK payload.")

    companion object {
        @Volatile
        private var sharedInstance: AppUpdateManager? = null

        fun getInstance(context: Context): AppUpdateManager {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: AppUpdateManager(context.applicationContext).also {
                    sharedInstance = it
                }
            }
        }

        fun getCurrentVersionCode(context: Context): Long {
            return try {
                val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageInfo(
                        context.packageName,
                        PackageManager.PackageInfoFlags.of(0)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(context.packageName, 0)
                }
                PackageInfoCompat.getLongVersionCode(packageInfo)
            } catch (_: Exception) {
                BuildConfig.VERSION_CODE.toLong()
            }
        }

        fun canRequestPackageInstalls(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.packageManager.canRequestPackageInstalls()
            } else {
                true
            }
        }

        fun isValidHttpsUpdateUrl(rawUrl: String): Boolean {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it.isISOControl() }) {
                return false
            }
            return try {
                val uri = URI(trimmed)
                val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
                val host = uri.host?.lowercase(Locale.ROOT) ?: return false
                if (scheme != "https" || host.isBlank()) return false
                if (host == "localhost" || host.endsWith(".local")) return false
                if (isPrivateOrLoopbackIpLiteral(host)) return false
                true
            } catch (_: Exception) {
                false
            }
        }

        private fun isPrivateOrLoopbackIpLiteral(host: String): Boolean {
            val cleanHost = host.removePrefix("[").removeSuffix("]")
            val isIpLiteral = cleanHost.all { it.isDigit() || it == '.' } || cleanHost.contains(':')
            if (!isIpLiteral) return false
            return try {
                val address = InetAddress.getByName(cleanHost)
                address.isAnyLocalAddress ||
                    address.isLoopbackAddress ||
                    address.isLinkLocalAddress ||
                    address.isSiteLocalAddress
            } catch (_: Exception) {
                true
            }
        }

        private fun resolveConfinedFile(baseDir: File, fileName: String): File {
            val canonicalBase = baseDir.canonicalPath
            val target = File(baseDir, fileName)
            val canonicalTarget = target.canonicalPath
            val prefix = if (canonicalBase.endsWith(File.separator)) {
                canonicalBase
            } else {
                canonicalBase + File.separator
            }
            if (!canonicalTarget.startsWith(prefix)) {
                throw SecurityException("Invalid update file path.")
            }
            return target
        }

        private fun hasZipMagicHeader(file: File): Boolean {
            val header = ByteArray(4)
            val read = FileInputStream(file).use { it.read(header) }
            return read == 4 &&
                header[0] == 0x50.toByte() && // P
                header[1] == 0x4B.toByte() && // K
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()
        }

        private fun createDefaultUpdateHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .addNetworkInterceptor { chain ->
                    val request = chain.request()
                    if (!request.url.isHttps || !isValidHttpsUpdateUrl(request.url.toString())) {
                        throw IOException("Blocked non-HTTPS or disallowed update redirect.")
                    }
                    chain.proceed(request)
                }
                .build()
        }
    }
}
