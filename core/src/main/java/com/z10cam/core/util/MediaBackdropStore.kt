package com.z10cam.core.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.z10cam.core.model.Z10CamConstants
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Stores user-picked static images, dynamic MP4 wallpapers, Hero card media, custom
 * bottom-bar chibi icons, GameCube sidebar media, Origin Island expanded wallpaper, and
 * AboutPhone custom banner inside app-private filesDir/z10_studio/.
 * All reads are strictly local and offline (zero external server or network access).
 */
object MediaBackdropStore {

    private const val DIR_NAME = "z10_studio"

    fun studioDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    fun backdropUriFor(fileName: String): Uri =
        Uri.parse("content://${Z10CamConstants.BACKDROP_AUTHORITY}/media/$fileName")

    fun isSafeMediaFileName(name: String?): Boolean {
        if (name.isNullOrBlank() || name.length > 120) return false
        if (name.contains("..") || name.contains("/") || name.contains("\\")) return false
        return name.all { it.isLetterOrDigit() || it == '_' || it == '-' || it == '.' }
    }

    fun isVideoFileName(name: String?): Boolean {
        val lower = name?.lowercase(Locale.US) ?: return false
        return lower.endsWith(".mp4") || lower.endsWith(".m4v") || lower.endsWith(".webm") || lower.endsWith(".mkv")
    }

    fun resolveFile(context: Context, fileName: String): File? {
        if (fileName.isBlank()) return null
        val safe = File(fileName).name
        val f = File(studioDir(context), safe)
        return if (f.isFile && f.length() > 0L) f else null
    }

    /**
     * Imports and downscales an image URI cleanly to WebP (max 1440px) so GPU texture
     * memory stays ultra-light and 144Hz scrolling never stutters.
     */
    fun importImage(
        context: Context,
        uri: Uri,
        slotName: String,
        maxDim: Int = 1440,
    ): String? = runCatching {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while ((bounds.outWidth / sample) > maxDim * 2 || (bounds.outHeight / sample) > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return null
        val scaled = if (decoded.width > maxDim || decoded.height > maxDim) {
            val scale = maxDim.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
            val nw = (decoded.width * scale).toInt().coerceAtLeast(1)
            val nh = (decoded.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, nw, nh, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val outName = "${slotName}_${System.currentTimeMillis()}.webp"
        val outFile = File(studioDir(context), outName)
        FileOutputStream(outFile).use { fos ->
            scaled.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, fos)
        }
        scaled.recycle()

        // Clean up older files for the same slot so storage stays tiny
        studioDir(context).listFiles()?.forEach { old ->
            if (old.name != outName && old.name.startsWith("${slotName}_")) {
                old.delete()
            }
        }
        outName
    }.getOrNull()

    /**
     * Copies a user-picked video (MP4/WebM) into private storage for dynamic wallpaper / hero card.
     * Capped at 120 MB to protect disk space.
     */
    fun importVideo(
        context: Context,
        uri: Uri,
        slotName: String,
    ): String? = runCatching {
        val outName = "${slotName}_${System.currentTimeMillis()}.mp4"
        val outFile = File(studioDir(context), outName)
        val maxBytes = 120L * 1024L * 1024L
        var total = 0L
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        outFile.delete()
                        return null
                    }
                    output.write(buf, 0, read)
                }
            }
        } ?: return null
        if (total <= 0L) {
            outFile.delete()
            return null
        }
        studioDir(context).listFiles()?.forEach { old ->
            if (old.name != outName && old.name.startsWith("${slotName}_")) {
                old.delete()
            }
        }
        outName
    }.getOrNull()

    fun deleteFile(context: Context, fileName: String) {
        if (fileName.isBlank()) return
        runCatching {
            val safe = File(fileName).name
            File(studioDir(context), safe).delete()
        }
    }

    fun clearAllMedia(context: Context) {
        runCatching {
            studioDir(context).listFiles()?.forEach { it.delete() }
        }
    }
}
