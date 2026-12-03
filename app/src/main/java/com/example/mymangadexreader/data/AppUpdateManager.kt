package com.example.mymangadexreader.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.mymangadexreader.BuildConfig
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

sealed interface AppUpdateCheckResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : AppUpdateCheckResult
    data object UpToDate : AppUpdateCheckResult
    data class Error(val message: String) : AppUpdateCheckResult
}

sealed interface ApkDownloadState {
    data object Idle : ApkDownloadState
    data class Downloading(
        val progress: Float?,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : ApkDownloadState
    data class Downloaded(val apkFile: File) : ApkDownloadState
    data class Error(val message: String) : ApkDownloadState
}

/**
 * Checks GitHub Releases for newer APK builds, downloads them into app cache,
 * and launches the Android package installer via FileProvider.
 */
object AppUpdateManager {

    const val GITHUB_LATEST_RELEASE_URL =
        "https://api.github.com/repos/kiuen123/MyMangaDexReader/releases/latest"
    private const val APK_UPDATES_DIR = "apk_updates"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun normalizeVersion(tagOrVersion: String): String {
        return tagOrVersion.trim().removePrefix("v").removePrefix("V")
    }

    fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
        val remoteNorm = normalizeVersion(remoteVersion)
        val currentNorm = normalizeVersion(currentVersion)
        if (remoteNorm.isBlank() || currentNorm.isBlank()) return false

        val remoteCore = remoteNorm.substringBefore('-').substringBefore('+')
        val currentCore = currentNorm.substringBefore('-').substringBefore('+')
        val remoteParts = remoteCore.split('.').map { it.toIntOrNull() ?: 0 }
        val currentParts = currentCore.split('.').map { it.toIntOrNull() ?: 0 }

        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }

        // Same numeric core: stable release is considered newer than pre-release
        val remotePre = remoteNorm.contains('-')
        val currentPre = currentNorm.contains('-')
        return !remotePre && currentPre
    }

    fun parseReleaseJson(jsonBody: String): AppReleaseInfo? {
        return runCatching {
            val root = JsonParser.parseString(jsonBody).asJsonObject
            if (root.get("draft")?.takeIf { it.isJsonPrimitive }?.asBoolean == true) return null
            if (root.get("prerelease")?.takeIf { it.isJsonPrimitive }?.asBoolean == true) return null

            val tagName = root.get("tag_name")?.takeIf { it.isJsonPrimitive }?.asString?.trim()
                ?: return null
            val versionName = normalizeVersion(tagName)
            val releaseName = root.get("name")?.takeIf { it.isJsonPrimitive }?.asString?.trim()
                ?.takeIf { it.isNotEmpty() } ?: "MyMangaDexReader $tagName"
            val releaseNotes = root.get("body")?.takeIf { it.isJsonPrimitive }?.asString?.trim()
                ?: ""
            val htmlUrl = root.get("html_url")?.takeIf { it.isJsonPrimitive }?.asString?.trim()
                ?: "https://github.com/kiuen123/MyMangaDexReader/releases/tag/$tagName"

            val assets = root.getAsJsonArray("assets") ?: return null
            data class ApkCandidate(val name: String, val url: String, val size: Long)

            val apkCandidates = assets.mapNotNull { el ->
                if (!el.isJsonObject) return@mapNotNull null
                val obj = el.asJsonObject
                val name = obj.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: return@mapNotNull null
                val url = obj.get("browser_download_url")?.takeIf { it.isJsonPrimitive }?.asString ?: return@mapNotNull null
                val size = obj.get("size")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L
                if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                    ApkCandidate(name, url, size)
                } else null
            }

            val chosen = apkCandidates.firstOrNull { !it.name.endsWith("-unsigned.apk", ignoreCase = true) }
                ?: apkCandidates.firstOrNull()
                ?: return null

            AppReleaseInfo(
                tagName = tagName,
                versionName = versionName,
                releaseName = releaseName,
                releaseNotes = releaseNotes,
                apkDownloadUrl = chosen.url,
                apkFileName = chosen.name,
                apkSizeBytes = chosen.size,
                htmlUrl = htmlUrl
            )
        }.getOrNull()
    }

    suspend fun checkForUpdate(
        forceManual: Boolean = false,
        releaseUrl: String = GITHUB_LATEST_RELEASE_URL,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): AppUpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(releaseUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "MyMangaDexReader/${BuildConfig.VERSION_NAME}")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext AppUpdateCheckResult.Error(
                        "Không thể kiểm tra cập nhật (HTTP ${response.code})"
                    )
                }
                val body = response.body?.string().orEmpty()
                val release = parseReleaseJson(body)
                    ?: return@withContext AppUpdateCheckResult.UpToDate

                if (!isNewerVersion(release.versionName, currentVersion)) {
                    return@withContext AppUpdateCheckResult.UpToDate
                }

                if (!forceManual && AppPreferences.skippedUpdateVersion == release.versionName) {
                    return@withContext AppUpdateCheckResult.UpToDate
                }

                AppUpdateCheckResult.UpdateAvailable(release)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppUpdateCheckResult.Error(
                e.localizedMessage ?: "Lỗi kết nối khi kiểm tra cập nhật"
            )
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: AppReleaseInfo,
        onState: (ApkDownloadState) -> Unit
    ): ApkDownloadState = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, APK_UPDATES_DIR)
        cleanupDir(updatesDir)
        updatesDir.mkdirs()

        val safeName = release.apkFileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val tempFile = File(updatesDir, "$safeName.tmp")
        val targetFile = File(updatesDir, safeName)

        try {
            onState(ApkDownloadState.Downloading(progress = null, bytesDownloaded = 0L, totalBytes = release.apkSizeBytes))
            val request = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("User-Agent", "MyMangaDexReader/${BuildConfig.VERSION_NAME}")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val err = ApkDownloadState.Error("Tải bản cập nhật thất bại (HTTP ${response.code})")
                    onState(err)
                    return@withContext err
                }
                val body = response.body ?: run {
                    val err = ApkDownloadState.Error("Phản hồi tải APK trống")
                    onState(err)
                    return@withContext err
                }
                val total = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                var downloaded = 0L
                var lastEmitTime = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitTime >= 100L) {
                                lastEmitTime = now
                                val progress = if (total > 0L) {
                                    (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                } else null
                                onState(ApkDownloadState.Downloading(progress, downloaded, total))
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            val done = ApkDownloadState.Downloaded(targetFile)
            onState(done)
            done
        } catch (e: CancellationException) {
            tempFile.delete()
            throw e
        } catch (e: Exception) {
            tempFile.delete()
            val err = ApkDownloadState.Error(e.localizedMessage ?: "Lỗi khi tải file APK")
            onState(err)
            err
        }
    }

    fun cleanupOldApks(context: Context) {
        runCatching {
            val updatesDir = File(context.cacheDir, APK_UPDATES_DIR)
            cleanupDir(updatesDir)
        }
    }

    private fun cleanupDir(dir: File) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            runCatching { file.delete() }
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
    }

    fun createInstallPermissionIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
}
