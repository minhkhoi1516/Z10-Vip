package com.z10cam.core.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class TelegramProfile(
    val username: String,
    val displayName: String,
    val avatar: Bitmap?,
)

/**
 * Lightweight, token-free Telegram public profile sync (`https://t.me/<username>`):
 * - Parses `og:title` (real display name) and `og:image` (real avatar URL) when online.
 * - Caches both in `context.cacheDir` for 12h so Settings opens instantly even offline.
 */
object TelegramProfileFetcher {

    private const val CACHE_TTL_MS = 12L * 60L * 60L * 1000L
    private val OG_TITLE_RE = Regex("""<meta\s+property=["']og:title["']\s+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val OG_IMAGE_RE = Regex("""<meta\s+property=["']og:image["']\s+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    fun peekCached(context: Context, username: String): TelegramProfile {
        val clean = username.trimStart('@')
        val metaFile = File(context.cacheDir, "tg_meta_$clean.txt")
        val imgFile = File(context.cacheDir, "tg_avatar_$clean.jpg")
        val name = runCatching {
            if (metaFile.exists()) metaFile.readLines().firstOrNull()?.takeIf { it.isNotBlank() } else null
        }.getOrNull() ?: "@$clean"
        val bmp = runCatching {
            if (imgFile.exists()) BitmapFactory.decodeFile(imgFile.absolutePath) else null
        }.getOrNull()
        return TelegramProfile(clean, name, bmp)
    }

    suspend fun loadOrSync(context: Context, username: String): TelegramProfile = withContext(Dispatchers.IO) {
        val clean = username.trimStart('@')
        val metaFile = File(context.cacheDir, "tg_meta_$clean.txt")
        val imgFile = File(context.cacheDir, "tg_avatar_$clean.jpg")
        val cached = peekCached(context, clean)

        val now = System.currentTimeMillis()
        val isFresh = metaFile.exists() && imgFile.exists() && (now - metaFile.lastModified() < CACHE_TTL_MS)
        if (isFresh && cached.avatar != null) {
            return@withContext cached
        }

        val fetched = runCatching {
            val html = httpGetText("https://t.me/$clean") ?: return@runCatching null
            val rawTitle = OG_TITLE_RE.find(html)?.groupValues?.getOrNull(1)
                ?.replace("Telegram: Contact @$clean", "")
                ?.replace("Telegram: View @$clean", "")
                ?.let { decodeHtmlEntities(it).trim() }
                ?.takeIf { it.isNotBlank() }
                ?: "@$clean"
            val imgUrl = OG_IMAGE_RE.find(html)?.groupValues?.getOrNull(1)
                ?.let { decodeHtmlEntities(it).trim() }
                ?.takeIf { it.startsWith("http") && !it.contains("telegram-logo", ignoreCase = true) }

            var bmp: Bitmap? = cached.avatar
            if (imgUrl != null) {
                val bytes = httpGetBytes(imgUrl)
                if (bytes != null && bytes.size > 256) {
                    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (decoded != null) {
                        bmp = decoded
                        runCatching { imgFile.writeBytes(bytes) }
                    }
                }
            }
            runCatching { metaFile.writeText(rawTitle) }
            TelegramProfile(clean, rawTitle, bmp)
        }.getOrNull()

        fetched ?: cached
    }

    fun openTelegramProfile(context: Context, username: String) {
        val clean = username.trimStart('@')
        val tgIntent = Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?domain=$clean")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching {
            context.startActivity(tgIntent)
            true
        }.getOrDefault(false)
        if (!opened) {
            openUrl(context, "https://t.me/$clean")
        }
    }

    fun openUrl(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private fun httpGetText(urlStr: String): String? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4000
            readTimeout = 4000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36")
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
        } finally {
            conn.disconnect()
        }
    }

    private fun httpGetBytes(urlStr: String): ByteArray? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36")
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { it.readBytes() }
            } else null
        } finally {
            conn.disconnect()
        }
    }

    private fun decodeHtmlEntities(s: String): String = s
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
}
