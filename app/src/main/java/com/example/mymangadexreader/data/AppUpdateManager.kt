package com.example.mymangadexreader.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.mymangadexreader.BuildConfig
import com.google.gson.JsonParser
import java.io.Serializable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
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
) : Serializable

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

/** Owns the APK download so it outlives the update dialog, which the app lock and rotation remove from the screen. */
internal class ApkDownloader(private val scope: CoroutineScope) {
    data class Current(val tagName: String, val state: ApkDownloadState, val openInstaller: Boolean = false)

    private val _current = MutableStateFlow<Current?>(null)
    val current: StateFlow<Current?> = _current.asStateFlow()
    private var job: Job? = null

    /** True while a file in the update folder is being written or waits to be installed. */
    val ownsFiles: Boolean
        get() = _current.value?.state.let { it is ApkDownloadState.Downloading || it is ApkDownloadState.Downloaded }

    @Synchronized
    fun start(tagName: String, download: suspend (onState: (ApkDownloadState) -> Unit) -> ApkDownloadState) {
        job?.cancel()
        _current.value = Current(tagName, ApkDownloadState.Downloading(progress = null, bytesDownloaded = 0L, totalBytes = 0L))
        job = scope.launch {
            val self = coroutineContext.job
            val result = download { state -> publish(self, Current(tagName, state)) }
            publish(self, Current(tagName, result, openInstaller = result is ApkDownloadState.Downloaded))
        }
    }

    @Synchronized
    fun cancel() {
        job?.cancel()
        _current.value = null
    }

    /** Shares the lock with [cancel] and [start]: a cancelled download can never overwrite what came after it. */
    @Synchronized
    private fun publish(from: Job, value: Current) {
        if (from.isActive) _current.value = value
    }

    /** The installer opens by itself only once per download. */
    @Synchronized
    fun installerOpened() {
        _current.value = _current.value?.copy(openInstaller = false)
    }
}

/**
 * Checks GitHub Releases for newer APK builds, downloads them into app cache,
 * and launches the Android package installer via FileProvider.
 */
object AppUpdateManager {
    internal val apkDownloader = ApkDownloader(CoroutineScope(SupervisorJob() + Dispatchers.Default))

    const val GITHUB_LATEST_RELEASE_URL =
        "https://api.github.com/repos/kiuen123/MyMangaDexReader/releases/latest"
    const val GITHUB_WEB_BASE_URL =
        "https://github.com/kiuen123/MyMangaDexReader"
    private const val APK_UPDATES_DIR = "apk_updates"

    private data class ApkCandidate(val name: String, val url: String, val size: Long)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val noRedirectHttpClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private fun chooseBestApk(candidates: List<ApkCandidate>): ApkCandidate? {
        return candidates.firstOrNull { !it.name.endsWith("-unsigned.apk", ignoreCase = true) }
            ?: candidates.firstOrNull()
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

            val chosen = chooseBestApk(apkCandidates) ?: return null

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

    /**
     * Extracts and decodes the release tag from a GitHub `/releases/latest` redirect URL.
     */
    fun parseTagFromRedirectLocation(
        location: String?,
        baseUrl: String = GITHUB_WEB_BASE_URL
    ): String? {
        val rawLocation = location?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val resolved = baseUrl.toHttpUrlOrNull()?.resolve(rawLocation) ?: rawLocation.toHttpUrlOrNull()
        if (resolved != null) {
            val segments = resolved.pathSegments
            val tagIdx = segments.indexOfLast { it == "tag" }
            if (tagIdx > 0 && segments[tagIdx - 1] == "releases" && tagIdx + 1 < segments.size) {
                return segments[tagIdx + 1].trim().takeIf { it.isNotEmpty() }
            }
            return null
        }
        if (!rawLocation.contains("/releases/tag/")) return null
        return rawLocation.substringAfter("/releases/tag/")
            .substringBefore('?')
            .substringBefore('#')
            .trimEnd('/')
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    /**
     * Parses APK download links and approximate file sizes from GitHub's `expanded_assets` HTML fragment.
     */
    fun parseExpandedAssetsHtml(
        html: String,
        baseUrl: String = GITHUB_WEB_BASE_URL
    ): Triple<String, String, Long>? {
        val baseHttpUrl = baseUrl.toHttpUrlOrNull()
        val listItems = Regex("""<li\b[\s\S]*?</li>""", RegexOption.IGNORE_CASE)
            .findAll(html)
            .map { it.value }
            .toList()
        val blocks = if (listItems.isNotEmpty()) listItems else listOf(html)
        val hrefRegex = Regex("""href\s*=\s*"([^"]+?\.apk(?:\?[^"]*)?)"""", RegexOption.IGNORE_CASE)
        val sizeRegex = Regex(""">(\d+(?:\.\d+)?)\s*(B|KB|KiB|MB|MiB|GB|GiB)<""", RegexOption.IGNORE_CASE)

        val candidates = blocks.mapNotNull { block ->
            val href = hrefRegex.find(block)?.groupValues?.get(1) ?: return@mapNotNull null
            val resolvedUrl = baseHttpUrl?.resolve(href) ?: href.toHttpUrlOrNull() ?: return@mapNotNull null
            val fileName = resolvedUrl.pathSegments.lastOrNull()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val sizeBytes = sizeRegex.find(block)?.let { match ->
                parseHumanSizeToBytes(match.groupValues[1], match.groupValues[2])
            } ?: 0L
            ApkCandidate(fileName, resolvedUrl.toString(), sizeBytes)
        }

        val chosen = chooseBestApk(candidates) ?: return null
        return Triple(chosen.name, chosen.url, chosen.size)
    }

    private fun parseHumanSizeToBytes(valueStr: String, unitStr: String): Long {
        val value = valueStr.toDoubleOrNull() ?: return 0L
        val multiplier = when (unitStr.uppercase(Locale.US)) {
            "B" -> 1.0
            "KB", "KIB" -> 1024.0
            "MB", "MIB" -> 1024.0 * 1024.0
            "GB", "GIB" -> 1024.0 * 1024.0 * 1024.0
            else -> return 0L
        }
        return (value * multiplier).toLong()
    }

    /**
     * Extracts release title and plain-text notes for [tagName] from GitHub's `releases.atom` feed.
     */
    fun parseReleaseAtomMetadata(atomXml: String, tagName: String): Pair<String, String>? {
        val entryRegex = Regex("""<entry\b[\s\S]*?</entry>""", RegexOption.IGNORE_CASE)
        val escapedTag = Regex.escape(tagName)
        val tagMatcher = Regex("""(/releases/tag/|/)$escapedTag(["'<\s?#])""")
        val matchingEntry = entryRegex.findAll(atomXml)
            .map { it.value }
            .firstOrNull { entry -> tagMatcher.containsMatchIn(entry) }
            ?: return null

        val rawTitle = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
            .find(matchingEntry)?.groupValues?.get(1)?.let(::unescapeXml)?.trim().orEmpty()
        val rawContent = Regex("""<content[^>]*>([\s\S]*?)</content>""", RegexOption.IGNORE_CASE)
            .find(matchingEntry)?.groupValues?.get(1)?.let(::unescapeXml).orEmpty()

        val plainNotes = htmlToPlainText(rawContent)
        val title = rawTitle.ifEmpty { "MyMangaDexReader $tagName" }
        return title to plainNotes
    }

    private fun unescapeXml(text: String): String {
        return text
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
    }

    private fun htmlToPlainText(html: String): String {
        if (html.isBlank()) return ""
        return html
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</(p|div|h[1-6]|li)>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<li\b[^>]*>""", RegexOption.IGNORE_CASE), "• ")
            .replace(Regex("""<[^>]+>"""), "")
            .replace(Regex("""[ \t]+\n"""), "\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    private fun evaluateRelease(
        release: AppReleaseInfo?,
        currentVersion: String,
        forceManual: Boolean
    ): AppUpdateCheckResult {
        if (release == null || !isNewerVersion(release.versionName, currentVersion)) {
            return AppUpdateCheckResult.UpToDate
        }
        if (!forceManual && AppPreferences.skippedUpdateVersion == release.versionName) {
            return AppUpdateCheckResult.UpToDate
        }
        return AppUpdateCheckResult.UpdateAvailable(release)
    }

    private fun checkForUpdateViaWeb(
        baseUrl: String,
        currentVersion: String,
        forceManual: Boolean
    ): AppUpdateCheckResult {
        val baseHttpUrl = baseUrl.toHttpUrlOrNull()
            ?: return AppUpdateCheckResult.Error("URL cập nhật không hợp lệ")
        val latestUrl = baseHttpUrl.newBuilder()
            .addPathSegments("releases/latest")
            .build()

        val latestReq = Request.Builder()
            .url(latestUrl)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("User-Agent", "MyMangaDexReader/${BuildConfig.VERSION_NAME}")
            .build()

        val tagName = noRedirectHttpClient.newCall(latestReq).execute().use { response ->
            when {
                response.code in 300..399 -> {
                    parseTagFromRedirectLocation(response.header("Location"), baseUrl)
                }
                response.isSuccessful -> {
                    parseTagFromRedirectLocation(response.request.url.toString(), baseUrl)
                        ?: Regex("""/releases/tag/([^"'?#<\s]+)""")
                            .find(response.body?.string().orEmpty())
                            ?.groupValues?.get(1)
                }
                else -> {
                    return AppUpdateCheckResult.Error("Không thể kiểm tra cập nhật (HTTP ${response.code})")
                }
            }
        } ?: return AppUpdateCheckResult.UpToDate

        val versionName = normalizeVersion(tagName)
        if (!isNewerVersion(versionName, currentVersion)) {
            return AppUpdateCheckResult.UpToDate
        }
        if (!forceManual && AppPreferences.skippedUpdateVersion == versionName) {
            return AppUpdateCheckResult.UpToDate
        }

        val assetsUrl = baseHttpUrl.newBuilder()
            .addPathSegments("releases/expanded_assets")
            .addPathSegment(tagName)
            .build()
        val assetsReq = Request.Builder()
            .url(assetsUrl)
            .header("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
            .header("User-Agent", "MyMangaDexReader/${BuildConfig.VERSION_NAME}")
            .build()

        val apkAsset = httpClient.newCall(assetsReq).execute().use { response ->
            if (!response.isSuccessful) {
                return AppUpdateCheckResult.Error("Không thể tải thông tin bản cập nhật (HTTP ${response.code})")
            }
            parseExpandedAssetsHtml(response.body?.string().orEmpty(), baseUrl)
        } ?: return AppUpdateCheckResult.UpToDate

        val metadata = runCatching {
            val atomUrl = baseHttpUrl.newBuilder()
                .addPathSegments("releases.atom")
                .build()
            val atomReq = Request.Builder()
                .url(atomUrl)
                .header("Accept", "application/atom+xml,application/xml,text/xml,*/*;q=0.8")
                .header("User-Agent", "MyMangaDexReader/${BuildConfig.VERSION_NAME}")
                .build()
            httpClient.newCall(atomReq).execute().use { atomResp ->
                if (atomResp.isSuccessful) {
                    parseReleaseAtomMetadata(atomResp.body?.string().orEmpty(), tagName)
                } else null
            }
        }.getOrNull()

        val htmlUrl = baseHttpUrl.newBuilder()
            .addPathSegments("releases/tag")
            .addPathSegment(tagName)
            .build()
            .toString()

        val release = AppReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            releaseName = metadata?.first ?: "MyMangaDexReader $tagName",
            releaseNotes = metadata?.second.orEmpty(),
            apkDownloadUrl = apkAsset.second,
            apkFileName = apkAsset.first,
            apkSizeBytes = apkAsset.third,
            htmlUrl = htmlUrl
        )
        return AppUpdateCheckResult.UpdateAvailable(release)
    }

    suspend fun checkForUpdate(
        forceManual: Boolean = false,
        releaseUrl: String = GITHUB_LATEST_RELEASE_URL,
        currentVersion: String = BuildConfig.VERSION_NAME,
        webFallbackBaseUrl: String? = if (releaseUrl == GITHUB_LATEST_RELEASE_URL) GITHUB_WEB_BASE_URL else null
    ): AppUpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(releaseUrl)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "MyMangaDexReader/${BuildConfig.VERSION_NAME}")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val code = response.code
                    val rateLimited = response.header("X-RateLimit-Remaining") == "0" ||
                        response.body?.string().orEmpty().contains("rate limit", ignoreCase = true)

                    if ((code == 403 || code == 429) && !webFallbackBaseUrl.isNullOrBlank()) {
                        val fallbackResult = try {
                            checkForUpdateViaWeb(webFallbackBaseUrl, currentVersion, forceManual)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                        if (fallbackResult != null && fallbackResult !is AppUpdateCheckResult.Error) {
                            return@withContext fallbackResult
                        }
                    }

                    val message = if ((code == 403 || code == 429) && rateLimited) {
                        "GitHub API đang giới hạn lượt truy cập (HTTP $code), vui lòng thử lại sau"
                    } else {
                        "Không thể kiểm tra cập nhật (HTTP $code)"
                    }
                    return@withContext AppUpdateCheckResult.Error(message)
                }

                val body = response.body?.string().orEmpty()
                val release = parseReleaseJson(body)
                evaluateRelease(release, currentVersion, forceManual)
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
        // Unique name: a cancelled download may still be running and deletes its own file when it ends.
        val tempFile = File.createTempFile(safeName, ".tmp", updatesDir)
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

            // A cancel during the last read is noticed only here, before touching a file a newer download may own.
            currentCoroutineContext().ensureActive()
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
        if (apkDownloader.ownsFiles) return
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
