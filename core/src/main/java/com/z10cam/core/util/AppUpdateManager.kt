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
 * - Accelerates APK downloads via `gh-proxy` mirrors (`gh-proxy.com` -> `ghfast.top` -> direct GitHub).
 * - Verifies downloaded APK package identity (`com.arya.z10suite`) before invoking system installer.
 */
object AppUpdateManager {

    const val REPO_OWNER = "minhkhoi1516"
    const val REPO_NAME = "Z10-Vip"
    private const val RELEASES_API = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=15"
    private const val USER_AGENT = "Z10Vip-OTA/1.0"

    private val GH_PROXY_PREFIXES = listOf(
        "gh-proxy.com" to "https://gh-proxy.com/",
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
    ) {
        if (!autoCheckEnabled || autoCheckAttempted) return
        autoCheckAttempted = true
        val outcome = checkForUpdate(
            context = context,
            channel = channel,
            ignoreSkippedTag = false,
            skippedTag = skippedTag,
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
    ): UpdateCheckOutcome {
        val currentVer = installedVersionName(context)
        if (_isChecking.value) return UpdateCheckOutcome.UpToDate(currentVer)
        _isChecking.value = true
        return try {
            withContext(Dispatchers.IO) {
                val conn = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                try {
                    val code = conn.responseCode
                    if (code == 404) {
                        return@withContext UpdateCheckOutcome.NoPublicRelease(currentVer)
                    }
                    if (code !in 200..299) {
                        return@withContext UpdateCheckOutcome.Failed("HTTP $code")
                    }
                    val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val releases = json.decodeFromString<List<GhReleaseDto>>(raw)
                        .filter { !it.draft && it.assets.any { a -> a.name.endsWith(".apk", ignoreCase = true) } }
                    if (releases.isEmpty()) {
                        return@withContext UpdateCheckOutcome.NoPublicRelease(currentVer)
                    }

                    val wantNightly = channel.equals("NIGHTLY", ignoreCase = true)
                    val chosen = if (wantNightly) {
                        releases.maxByOrNull { it.publishedAt }
                    } else {
                        releases.filter { !it.prerelease && !isNightlyTag(it.tagName) }
                            .maxByOrNull { it.publishedAt }
                    } ?: return@withContext UpdateCheckOutcome.NoPublicRelease(currentVer)

                    val apkAsset = chosen.assets.firstOrNull {
                        it.name.endsWith(".apk", ignoreCase = true) && it.name.contains("release", ignoreCase = true)
                    } ?: chosen.assets.first { it.name.endsWith(".apk", ignoreCase = true) }

                    val info = AppReleaseInfo(
                        tagName = chosen.tagName.ifBlank { chosen.name },
                        title = chosen.name.ifBlank { chosen.tagName },
                        changelog = chosen.body.trim(),
                        isNightly = chosen.prerelease || isNightlyTag(chosen.tagName),
                        publishedAt = chosen.publishedAt.take(10),
                        apkName = apkAsset.name,
                        apkDownloadUrl = apkAsset.browserDownloadUrl,
                        apkSizeBytes = apkAsset.size,
                        htmlUrl = chosen.htmlUrl,
                    )

                    if (!isNewerThanInstalled(currentVer, info)) {
                        return@withContext UpdateCheckOutcome.UpToDate(currentVer)
                    }
                    if (!ignoreSkippedTag && skippedTag.isNotBlank() && skippedTag == info.tagName) {
                        return@withContext UpdateCheckOutcome.UpToDate(currentVer)
                    }
                    if (ignoreSkippedTag) {
                        _pendingUpdate.value = info
                    }
                    UpdateCheckOutcome.UpdateAvailable(info, currentVer)
                } finally {
                    conn.disconnect()
                }
            }
        } catch (t: Throwable) {
            UpdateCheckOutcome.Failed(t.message ?: t.javaClass.simpleName)
        } finally {
            _isChecking.value = false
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
