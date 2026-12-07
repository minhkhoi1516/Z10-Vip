package com.z10cam.core.lut

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import kotlin.math.floor

/**
 * Parses standard Adobe .cube 3D LUT files (17³, 32³, 33³, 64³, etc.) and trilinearly
 * resamples them into VivoCamera's exact 1024x32 (32x32x32 horizontal strip: x = b*32 + r, y = g)
 * lossless PNG format encoded as Base64 for zero-permission delivery via LSPosed RemotePreferences.
 */
object CubeLutParser {

    data class ParsedLut(
        val title: String,
        val sourceSize: Int,
        val pngBase64: String,
        val pngByteSize: Int,
    )

    private const val TARGET_SIZE = 32
    private const val MAX_CUBE_DIM = 65

    fun importFromUri(context: Context, uri: Uri): Result<ParsedLut> = runCatching {
        val displayName = resolveDisplayName(context, uri) ?: "Custom LUT"
        val stream = context.contentResolver.openInputStream(uri)
            ?: error("Unable to open selected file")
        stream.use { parseToVivoPngBase64(it, displayName).getOrThrow() }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: uri.lastPathSegment?.substringAfterLast('/')
    }.getOrNull()

    fun parseToVivoPngBase64(input: InputStream, fallbackName: String): Result<ParsedLut> = runCatching {
        var title = fallbackName.removeSuffix(".cube").removeSuffix(".CUBE").trim()
        var size = 0
        var domMinR = 0f
        var domMinG = 0f
        var domMinB = 0f
        var domMaxR = 1f
        var domMaxG = 1f
        var domMaxB = 1f
        var table: FloatArray? = null
        var idx = 0

        BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
            var rawLine = reader.readLine()
            while (rawLine != null) {
                val commentPos = rawLine.indexOf('#')
                val line = (if (commentPos >= 0) rawLine.substring(0, commentPos) else rawLine).trim()
                if (line.isNotEmpty()) {
                    when {
                        line.startsWith("TITLE", ignoreCase = true) -> {
                            val parsed = line.substring(5).trim().trim('"').trim()
                            if (parsed.isNotEmpty()) title = parsed
                        }
                        line.startsWith("LUT_3D_SIZE", ignoreCase = true) -> {
                            val parts = line.split(WHITESPACE_REGEX)
                            size = parts.getOrNull(1)?.toIntOrNull()
                                ?: error("Invalid LUT_3D_SIZE: $line")
                            require(size in 2..MAX_CUBE_DIM) {
                                "Unsupported LUT_3D_SIZE $size (expected 2..$MAX_CUBE_DIM)"
                            }
                            table = FloatArray(size * size * size * 3)
                        }
                        line.startsWith("LUT_1D_SIZE", ignoreCase = true) -> {
                            error("1D .cube LUTs are not supported; please import a 3D .cube LUT")
                        }
                        line.startsWith("DOMAIN_MIN", ignoreCase = true) -> {
                            val parts = line.split(WHITESPACE_REGEX)
                            if (parts.size >= 4) {
                                domMinR = parts[1].toFloatOrNull() ?: 0f
                                domMinG = parts[2].toFloatOrNull() ?: 0f
                                domMinB = parts[3].toFloatOrNull() ?: 0f
                            }
                        }
                        line.startsWith("DOMAIN_MAX", ignoreCase = true) -> {
                            val parts = line.split(WHITESPACE_REGEX)
                            if (parts.size >= 4) {
                                domMaxR = parts[1].toFloatOrNull() ?: 1f
                                domMaxG = parts[2].toFloatOrNull() ?: 1f
                                domMaxB = parts[3].toFloatOrNull() ?: 1f
                            }
                        }
                        else -> {
                            val first = line[0]
                            if (first in '0'..'9' || first == '-' || first == '.' || first == '+') {
                                val buf = table ?: error("Data rows appeared before LUT_3D_SIZE")
                                val parts = line.split(WHITESPACE_REGEX)
                                if (parts.size >= 3 && idx + 2 < buf.size) {
                                    buf[idx++] = parts[0].toFloat()
                                    buf[idx++] = parts[1].toFloat()
                                    buf[idx++] = parts[2].toFloat()
                                }
                            }
                        }
                    }
                }
                rawLine = reader.readLine()
            }
        }

        val src = table ?: error("Missing LUT_3D_SIZE header in .cube file")
        val expectedFloats = size * size * size * 3
        require(idx >= expectedFloats) {
            "Incomplete .cube data: got ${idx / 3} entries, expected ${size * size * size}"
        }

        val spanR = (domMaxR - domMinR).takeIf { it > 1e-5f } ?: 1f
        val spanG = (domMaxG - domMinG).takeIf { it > 1e-5f } ?: 1f
        val spanB = (domMaxB - domMinB).takeIf { it > 1e-5f } ?: 1f

        val width = TARGET_SIZE * TARGET_SIZE // 1024
        val height = TARGET_SIZE              // 32
        val pixels = IntArray(width * height)
        val outScale = 1f / (TARGET_SIZE - 1).toFloat()
        val maxIdx = (size - 1).toFloat()

        // Adobe .cube order: Red varies fastest, then Green, then Blue: index = ((b * N + g) * N + r) * 3
        for (b in 0 until TARGET_SIZE) {
            val bf = ((b * outScale - domMinB) / spanB).coerceIn(0f, 1f) * maxIdx
            val b0 = floor(bf).toInt().coerceIn(0, size - 1)
            val b1 = (b0 + 1).coerceAtMost(size - 1)
            val fb = bf - b0
            val xOff = b * TARGET_SIZE

            for (g in 0 until TARGET_SIZE) {
                val gf = ((g * outScale - domMinG) / spanG).coerceIn(0f, 1f) * maxIdx
                val g0 = floor(gf).toInt().coerceIn(0, size - 1)
                val g1 = (g0 + 1).coerceAtMost(size - 1)
                val fg = gf - g0
                val rowOff = g * width + xOff

                for (r in 0 until TARGET_SIZE) {
                    val rf = ((r * outScale - domMinR) / spanR).coerceIn(0f, 1f) * maxIdx
                    val r0 = floor(rf).toInt().coerceIn(0, size - 1)
                    val r1 = (r0 + 1).coerceAtMost(size - 1)
                    val fr = rf - r0

                    val c000 = ((b0 * size + g0) * size + r0) * 3
                    val c100 = ((b0 * size + g0) * size + r1) * 3
                    val c010 = ((b0 * size + g1) * size + r0) * 3
                    val c110 = ((b0 * size + g1) * size + r1) * 3
                    val c001 = ((b1 * size + g0) * size + r0) * 3
                    val c101 = ((b1 * size + g0) * size + r1) * 3
                    val c011 = ((b1 * size + g1) * size + r0) * 3
                    val c111 = ((b1 * size + g1) * size + r1) * 3

                    val outR = trilinear(src, c000, c100, c010, c110, c001, c101, c011, c111, 0, fr, fg, fb)
                    val outG = trilinear(src, c000, c100, c010, c110, c001, c101, c011, c111, 1, fr, fg, fb)
                    val outB = trilinear(src, c000, c100, c010, c110, c001, c101, c011, c111, 2, fr, fg, fb)

                    val ri = (outR.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                    val gi = (outG.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                    val bi = (outB.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                    pixels[rowOff + r] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
                }
            }
        }

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pngBytes = try {
            bmp.setPixels(pixels, 0, width, 0, 0, width, height)
            val baos = ByteArrayOutputStream(32 * 1024)
            bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
            baos.toByteArray()
        } finally {
            bmp.recycle()
        }

        ParsedLut(
            title = title.ifEmpty { "Custom LUT" },
            sourceSize = size,
            pngBase64 = Base64.encodeToString(pngBytes, Base64.NO_WRAP),
            pngByteSize = pngBytes.size,
        )
    }

    @Suppress("LongParameterList")
    private fun trilinear(
        t: FloatArray,
        c000: Int, c100: Int, c010: Int, c110: Int,
        c001: Int, c101: Int, c011: Int, c111: Int,
        ch: Int,
        fr: Float, fg: Float, fb: Float,
    ): Float {
        val c00 = t[c000 + ch] * (1f - fr) + t[c100 + ch] * fr
        val c10 = t[c010 + ch] * (1f - fr) + t[c110 + ch] * fr
        val c01 = t[c001 + ch] * (1f - fr) + t[c101 + ch] * fr
        val c11 = t[c011 + ch] * (1f - fr) + t[c111 + ch] * fr
        val c0 = c00 * (1f - fg) + c10 * fg
        val c1 = c01 * (1f - fg) + c11 * fg
        return c0 * (1f - fb) + c1 * fb
    }

    private val WHITESPACE_REGEX = Regex("\\s+")
}
