package com.z10cam.core.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

@Serializable
private data class OtaManifestDto(
    val schemaVersion: Int = 1,
    val stable: OtaChannelEntryDto? = null,
    val nightly: OtaChannelEntryDto? = null,
)

@Serializable
private data class OtaChannelEntryDto(
    val tagName: String = "",
    val title: String = "",
    val changelog: String = "",
    val isNightly: Boolean = false,
    val publishedAt: String = "",
    val apkName: String = "",
    val apkDownloadUrl: String = "",
    val apkSizeBytes: Long = 0L,
    val htmlUrl: String = "",
)

@Serializable
private data class GhReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    @SerialName("published_at") val publishedAt: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GhAssetDto> = emptyList(),
)

@Serializable
private data class GhAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

data class AppReleaseInfo(
    val tagName: String,
    val title: String,
    val changelog: String,
    val isNightly: Boolean,
    val publishedAt: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val htmlUrl: String,
)

sealed class UpdateCheckOutcome {
    data class UpdateAvailable(val release: AppReleaseInfo, val currentVersion: String) : UpdateCheckOutcome()
    data class UpToDate(val currentVersion: String) : UpdateCheckOutcome()
    data class NoPublicRelease(val currentVersion: String) : UpdateCheckOutcome()
    data class Failed(val reason: String) : UpdateCheckOutcome()
}

enum class ApkInstallOutcome {
    LAUNCHED,
    NEEDS_UNKNOWN_SOURCES_PERMISSION,
    FAILED,
}

/**
 * Optional, non-forced in-app OTA updater for Z10 Vip (`minhkhoi1516/Z10-Vip`).
 * - Supports Stable & Nightly release channels.
 * - Tier 1: Zero-rate-limit static `update.json` fetched via `gh-proxy` mirrors -> raw GitHub.
 * - Tier 2: Automatic fallback to GitHub Releases API with `If-None-Match` ETag caching (304 = 0 quota).
 * - Accelerates APK downloads via verified `gh-proxy` mirrors with direct GitHub fallback.
 * - Verifies downloaded APK package identity (`com.arya.z10suite`) before invoking system installer.
 */
object AppUpdateManager {

    const val REPO_OWNER = "minhkhoi1516"
    const val REPO_NAME = "Z10-Vip"
    private const val MANIFEST_RAW_URL =
        "https://raw.githubusercontent.com/$REPO_OWNER/$REPO_NAME/main/update.json"
    private const val RELEASES_API = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=15"
    private const val USER_AGENT = "Z10Vip-OTA/1.0"

    private val GH_PROXY_PREFIXES = listOf(
        "gh-proxy.com" to "https://gh-proxy.com/",
        "edgeone.gh-proxy.org" to "https://edgeone.gh-proxy.org/",
        "gh-proxy.org" to "https://gh-proxy.org/",
        "ghfast.top" to "https://ghfast.top/",
    )

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val SEMVER_REGEX = Regex("(\\d+)\\.(\\d+)\\.(\\d+)")

    private val _pendingUpdate = MutableStateFlow<AppReleaseInfo?>(null)
    val pendingUpdate: StateFlow<AppReleaseInfo?> = _pendingUpdate.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading.asStateFlow()

    private val _downloadProgress = MutableStateFlow(-1f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    private val _activeMirrorLabel = MutableStateFlow("")
    val activeMirrorLabel: StateFlow<String> = _activeMirrorLabel.asStateFlow()

    @Volatile
    private var autoCheckAttempted = false

    fun installedVersionName(context: Context): String = runCatching {
        val info = if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        info.versionName?.ifBlank { "1.0.0" } ?: "1.0.0"
    }.getOrDefault("1.0.0")

    fun dismissPendingDialog() {
        if (!_isDownloading.value) {
            _pendingUpdate.value = null
        }
    }

    suspend fun maybeAutoCheckOnLaunch(
        context: Context,
        autoCheckEnabled: Boolean,
        channel: String,
        skippedTag: String,
        useGhProxy: Boolean = true,
    ) {
        if (!autoCheckEnabled || autoCheckAttempted) return
        autoCheckAttempted = true
        val outcome = checkForUpdate(
            context = context,
            channel = channel,
            ignoreSkippedTag = false,
            skippedTag = skippedTag,
            useGhProxy = useGhProxy,
        )
        if (outcome is UpdateCheckOutcome.UpdateAvailable) {
            _pendingUpdate.value = outcome.release
        }
    }

    suspend fun checkForUpdate(
        context: Context,
        channel: String,
        ignoreSkippedTag: Boolean,
        skippedTag: String,
        useGhProxy: Boolean = true,
    ): UpdateCheckOutcome {
        val currentVer = installedVersionName(context)
        if (_isChecking.value) return UpdateCheckOutcome.UpToDate(currentVer)
        _isChecking.value = true
        return try {
            withContext(Dispatchers.IO) {
                val wantNightly = channel.equals("NIGHTLY", ignoreCase = true)

                // Tier 1: Static update.json via gh-proxy -> raw GitHub (0 API rate-limit)
                val manifestInfo = fetchReleaseFromManifest(wantNightly, useGhProxy)
                var info = manifestInfo
                // On manual check, if manifest matches installed version, do a cheap ETag-cached API
                // probe (304 costs 0 quota) so manually published GitHub Releases are still found.
                if (info == null || (ignoreSkippedTag && !isNewerThanInstalled(currentVer, info))) {
                    when (val apiRes = fetchReleaseFromGitHubApi(context, wantNightly, currentVer)) {
                        is ApiFetchResult.Found -> info = apiRes.release
                        is ApiFetchResult.Outcome -> if (info == null) return@withContext apiRes.outcome
                    }
                }
                val resolved = info ?: return@withContext UpdateCheckOutcome.NoPublicRelease(currentVer)

                if (!isNewerThanInstalled(currentVer, resolved)) {
                    return@withContext UpdateCheckOutcome.UpToDate(currentVer)
                }
                if (!ignoreSkippedTag && skippedTag.isNotBlank() && skippedTag == resolved.tagName) {
                    return@withContext UpdateCheckOutcome.UpToDate(currentVer)
                }
                if (ignoreSkippedTag) {
                    _pendingUpdate.value = resolved
                }
                UpdateCheckOutcome.UpdateAvailable(resolved, currentVer)
            }
        } catch (t: Throwable) {
            UpdateCheckOutcome.Failed(t.message ?: t.javaClass.simpleName)
        } finally {
            _isChecking.value = false
        }
    }

    private sealed class ApiFetchResult {
        data class Found(val release: AppReleaseInfo) : ApiFetchResult()
        data class Outcome(val outcome: UpdateCheckOutcome) : ApiFetchResult()
    }

    private fun fetchReleaseFromManifest(wantNightly: Boolean, useGhProxy: Boolean): AppReleaseInfo? {
        val urls = buildMirrorChain(MANIFEST_RAW_URL, useGhProxy).map { it.second }
        for (urlStr in urls) {
            val parsed = runCatching {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 7_000
                    readTimeout = 7_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                try {
                    if (conn.responseCode !in 200..299) return@runCatching null
                    val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    if (!raw.trimStart().startsWith("{")) return@runCatching null
                    json.decodeFromString<OtaManifestDto>(raw)
                } finally {
                    conn.disconnect()
                }
            }.getOrNull() ?: continue

            val stable = parsed.stable?.toReleaseInfo(defaultNightly = false)
            val nightly = parsed.nightly?.toReleaseInfo(defaultNightly = true)
            val chosen = if (wantNightly) {
                when {
                    nightly != null && stable != null ->
                        if (nightly.publishedAt >= stable.publishedAt) nightly else stable
                    nightly != null -> nightly
                    else -> stable
                }
            } else {
                stable
            }
            if (chosen != null) return chosen
        }
        return null
    }

    private fun OtaChannelEntryDto.toReleaseInfo(defaultNightly: Boolean): AppReleaseInfo? {
        if (tagName.isBlank() || apkDownloadUrl.isBlank()) return null
        return AppReleaseInfo(
            tagName = tagName,
            title = title.ifBlank { tagName },
            changelog = changelog.trim(),
            isNightly = isNightly || defaultNightly || isNightlyTag(tagName),
            publishedAt = publishedAt.take(10),
            apkName = apkName.ifBlank { "Z10Vip-$tagName-release.apk" },
            apkDownloadUrl = apkDownloadUrl,
            apkSizeBytes = apkSizeBytes.coerceAtLeast(0L),
            htmlUrl = htmlUrl.ifBlank { "https://github.com/$REPO_OWNER/$REPO_NAME/releases/tag/$tagName" },
        )
    }

    private fun fetchReleaseFromGitHubApi(
        context: Context,
        wantNightly: Boolean,
        currentVer: String,
    ): ApiFetchResult {
        val cacheDir = File(context.cacheDir, "ota_api_cache").apply { mkdirs() }
        val etagFile = File(cacheDir, "releases.etag")
        val bodyFile = File(cacheDir, "releases.json")
        val savedEtag = runCatching { etagFile.takeIf { it.isFile }?.readText(Charsets.UTF_8)?.trim() }.getOrNull()

        val conn = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", USER_AGENT)
            if (!savedEtag.isNullOrBlank() && bodyFile.isFile) {
                setRequestProperty("If-None-Match", savedEtag)
            }
        }
        try {
            val code = conn.responseCode
            val raw = when {
                code == 304 && bodyFile.isFile -> bodyFile.readText(Charsets.UTF_8)
                code == 404 -> return ApiFetchResult.Outcome(UpdateCheckOutcome.NoPublicRelease(currentVer))
                code in 200..299 -> {
                    val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val newEtag = conn.getHeaderField("ETag")?.trim()
                    if (!newEtag.isNullOrBlank()) {
                        runCatching {
                            etagFile.writeText(newEtag, Charsets.UTF_8)
                            bodyFile.writeText(text, Charsets.UTF_8)
                        }
                    }
                    text
                }
                else -> return ApiFetchResult.Outcome(UpdateCheckOutcome.Failed("HTTP $code"))
            }

            val releases = json.decodeFromString<List<GhReleaseDto>>(raw)
                .filter { !it.draft && it.assets.any { a -> a.name.endsWith(".apk", ignoreCase = true) } }
            if (releases.isEmpty()) {
                return ApiFetchResult.Outcome(UpdateCheckOutcome.NoPublicRelease(currentVer))
            }

            val chosen = if (wantNightly) {
                releases.maxByOrNull { it.publishedAt }
            } else {
                releases.filter { !it.prerelease && !isNightlyTag(it.tagName) }
                    .maxByOrNull { it.publishedAt }
            } ?: return ApiFetchResult.Outcome(UpdateCheckOutcome.NoPublicRelease(currentVer))

            val apkAsset = chosen.assets.firstOrNull {
                it.name.endsWith(".apk", ignoreCase = true) && it.name.contains("release", ignoreCase = true)
            } ?: chosen.assets.first { it.name.endsWith(".apk", ignoreCase = true) }

            return ApiFetchResult.Found(
                AppReleaseInfo(
                    tagName = chosen.tagName.ifBlank { chosen.name },
                    title = chosen.name.ifBlank { chosen.tagName },
                    changelog = chosen.body.trim(),
                    isNightly = chosen.prerelease || isNightlyTag(chosen.tagName),
                    publishedAt = chosen.publishedAt.take(10),
                    apkName = apkAsset.name,
                    apkDownloadUrl = apkAsset.browserDownloadUrl,
                    apkSizeBytes = apkAsset.size,
                    htmlUrl = chosen.htmlUrl,
                ),
            )
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadUpdateApk(
        context: Context,
        release: AppReleaseInfo,
        useGhProxy: Boolean,
    ): Result<File> {
        if (_isDownloading.value) {
            return Result.failure(IllegalStateException("Download already in progress"))
        }
        _isDownloading.value = true
        _downloadProgress.value = -1f
        _activeMirrorLabel.value = ""
        return try {
            withContext(Dispatchers.IO) {
                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                // Clean stale cached update files before downloading
                updatesDir.listFiles()?.forEach { old -> runCatching { old.delete() } }

                val safeName = release.apkName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    .ifBlank { "Z10Vip-update.apk" }
                val partFile = File(updatesDir, "$safeName.part")
                val finalFile = File(updatesDir, safeName)

                val candidates = buildMirrorChain(release.apkDownloadUrl, useGhProxy)
                var lastErr: Throwable? = null

                for ((label, urlStr) in candidates) {
                    _activeMirrorLabel.value = label
                    _downloadProgress.value = -1f
                    runCatching { partFile.delete() }
                    val attempt = runCatching {
                        streamDownload(urlStr, partFile, release.apkSizeBytes) { readBytes, totalBytes ->
                            _downloadProgress.value = if (totalBytes > 0L) {
                                (readBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                -1f
                            }
                        }
                        verifyDownloadedApk(context, partFile)
                        if (finalFile.exists()) finalFile.delete()
                        if (!partFile.renameTo(finalFile)) {
                            partFile.copyTo(finalFile, overwrite = true)
                            partFile.delete()
                        }
                        finalFile
                    }
                    if (attempt.isSuccess) {
                        return@withContext attempt
                    }
                    lastErr = attempt.exceptionOrNull()
                }
                Result.failure(lastErr ?: IllegalStateException("All mirrors failed"))
            }
        } finally {
            _isDownloading.value = false
            _downloadProgress.value = -1f
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): ApkInstallOutcome {
        if (!apkFile.isFile) return ApkInstallOutcome.FAILED
        if (!context.packageManager.canRequestPackageInstalls()) {
            return runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                ApkInstallOutcome.NEEDS_UNKNOWN_SOURCES_PERMISSION
            }.getOrDefault(ApkInstallOutcome.FAILED)
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            ApkInstallOutcome.LAUNCHED
        }.getOrDefault(ApkInstallOutcome.FAILED)
    }

    private fun buildMirrorChain(rawUrl: String, useGhProxy: Boolean): List<Pair<String, String>> {
        val proxied = GH_PROXY_PREFIXES.map { (name, prefix) -> name to "$prefix$rawUrl" }
        val direct = listOf("GitHub" to rawUrl)
        return if (useGhProxy) proxied + direct else direct + proxied
    }

    private fun streamDownload(
        urlStr: String,
        dest: File,
        expectedBytes: Long,
        onProgress: (Long, Long) -> Unit,
    ) {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 12_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            val total = conn.contentLengthLong.takeIf { it > 0L } ?: expectedBytes
            var readTotal = 0L
            var lastEmit = 0L
            conn.inputStream.use { input ->
                FileOutputStream(dest).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        readTotal += n
                        if (readTotal - lastEmit >= 65_536L || (total > 0L && readTotal >= total)) {
                            lastEmit = readTotal
                            onProgress(readTotal, total)
                        }
                    }
                }
            }
            if (readTotal < 100_000L) {
                throw IllegalStateException("Downloaded file too small ($readTotal B)")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun verifyDownloadedApk(context: Context, apkFile: File) {
        val info = if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.PackageInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
        } ?: throw IllegalStateException("Invalid APK package")
        if (info.packageName != context.packageName) {
            throw IllegalStateException("Package mismatch: ${info.packageName}")
        }
    }

    private fun isNightlyTag(tag: String): Boolean {
        val lower = tag.lowercase()
        return lower.contains("nightly") || lower.contains("dev") || lower.contains("alpha") || lower.contains("beta")
    }

    internal fun isNewerThanInstalled(installedVersion: String, remote: AppReleaseInfo): Boolean {
        val localClean = installedVersion.trim().removePrefix("v").removePrefix("V")
        val remoteClean = remote.tagName.trim().removePrefix("v").removePrefix("V")
        if (remoteClean.equals(localClean, ignoreCase = true)) return false

        val localSem = parseSemver(localClean)
        val remoteSem = parseSemver(remoteClean)
        val localIsNightly = isNightlyTag(localClean)

        if (remote.isNightly) {
            // Nightly channel: offer any differing nightly build whose semver isn't older than installed
            if (localSem != null && remoteSem != null) {
                val cmp = compareSemver(remoteSem, localSem)
                if (cmp < 0) return false
            }
            return true
        }

        // Stable channel: strict semver upgrade (or upgrading from nightly to matching stable)
        if (localSem != null && remoteSem != null) {
            val cmp = compareSemver(remoteSem, localSem)
            return cmp > 0 || (cmp == 0 && localIsNightly)
        }
        return remoteClean != localClean
    }

    private fun parseSemver(s: String): Triple<Int, Int, Int>? {
        val m = SEMVER_REGEX.find(s) ?: return null
        return Triple(
            m.groupValues[1].toIntOrNull() ?: return null,
            m.groupValues[2].toIntOrNull() ?: return null,
            m.groupValues[3].toIntOrNull() ?: return null,
        )
    }

    private fun compareSemver(a: Triple<Int, Int, Int>, b: Triple<Int, Int, Int>): Int {
        if (a.first != b.first) return a.first.compareTo(b.first)
        if (a.second != b.second) return a.second.compareTo(b.second)
        return a.third.compareTo(b.third)
    }
}
