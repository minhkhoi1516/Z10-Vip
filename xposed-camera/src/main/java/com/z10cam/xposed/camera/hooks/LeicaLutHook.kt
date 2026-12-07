package com.z10cam.xposed.camera.hooks

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.z10cam.xposed.camera.HookContext
import java.io.File
import java.io.FileOutputStream
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import kotlin.math.pow

/**
 * Tier 1 Safe Hook: Pro 3D Color LUT Studio (Built-in Film/Leica + Custom .cube Importer).
 *
 * Profiles:
 *   1 = Leica Authentic (Summicron M-Look)
 *   2 = Leica Vibrant (Q3 / SL3)
 *   3 = Leica Monochrome HC (M11 Monochrom + Yellow Filter)
 *   4 = Ricoh GR Positive Film (punchy street micro-contrast & amber/teal film tone)
 *   5 = Kodak Portra 400 (creamy golden skin tones, warm midtones, pastel highlight roll-off)
 *   6 = Custom .cube 3D LUT (imported in Z10 Cam, resampled to 1024x32 PNG via RemotePreferences)
 *
 * Writes the 1024x32 PNG once to com.android.camera/cache/z10cam_luts/ (~25 KB, zero retained heap)
 * and redirects VivoCamera's native GL & Java LUT loaders for the selected filter slot.
 */
object LeicaLutHook {

    private const val GROUP = "3D Color LUT"
    private const val LUT_VERSION = 2

    private enum class BuiltinProfile(val id: Int, val fileName: String, val label: String) {
        LEICA_AUTHENTIC(1, "leica_authentic_v$LUT_VERSION.png", "Leica Authentic"),
        LEICA_VIBRANT(2, "leica_vibrant_v$LUT_VERSION.png", "Leica Vibrant"),
        LEICA_MONO_HC(3, "leica_mono_hc_v$LUT_VERSION.png", "Leica Monochrome HC"),
        RICOH_GR_POS(4, "ricoh_gr_positive_v$LUT_VERSION.png", "Ricoh GR Positive"),
        KODAK_PORTRA_400(5, "kodak_portra_400_v$LUT_VERSION.png", "Kodak Portra 400"),
        ;

        companion object {
            fun fromId(id: Int): BuiltinProfile? = entries.find { it.id == id }
        }
    }

    private fun targetSubstringsForSlot(slot: Int): Array<String> = when (slot) {
        0 -> arrayOf("new_filter_positive", "filter_classic_film")
        1 -> arrayOf("new_filter_humanities_fuji_nc", "new_filter_fuji_nc", "new_filter_back_photo_hdr_fuji_nc")
        2 -> arrayOf("new_filter_clear_blue")
        3 -> arrayOf("new_filter_classicmovie")
        4 -> arrayOf("new_filter_humanities_black_and_white", "new_filter_portrait_black_white", "new_filter_black_and_white")
        else -> arrayOf("new_filter_positive", "filter_classic_film")
    }

    fun apply(ctx: HookContext) {
        val profileId = ctx.config.leicaColorProfile
        if (profileId <= 0) return

        val lutFile: File?
        val label: String

        if (profileId == 6) {
            val b64 = ctx.customLutPngB64
            if (b64.isNullOrBlank()) {
                ctx.logWarn("Custom .cube LUT selected but no LUT data imported yet")
                return
            }
            lutFile = ensureCustomCubeLutFile(ctx.dataDir, b64)
            label = ctx.config.customLutName.ifBlank { "Custom .cube" }
        } else {
            val builtin = BuiltinProfile.fromId(profileId) ?: return
            lutFile = ensureBuiltinLutFile(ctx.dataDir, builtin)
            label = builtin.label
        }

        if (lutFile == null) {
            ctx.logWarn("3D LUT file generation failed for $label")
            return
        }

        val lutPath = lutFile.absolutePath
        val slotKeywords = targetSubstringsForSlot(ctx.config.leicaTargetSlot)
        val detail = "$label -> slot#${ctx.config.leicaTargetSlot}"

        fun matchesSlot(assetPath: String?): Boolean {
            if (assetPath == null || !assetPath.endsWith(".png", ignoreCase = true)) return false
            if (assetPath.contains("_mask", ignoreCase = true)) return false
            for (kw in slotKeywords) {
                if (assetPath.contains(kw, ignoreCase = true)) return true
            }
            return false
        }

        // 1. Native Vivo ImageProcessRenderEngine texture loader (primary live preview + capture engine)
        ctx.findClassOrNull("com.vivo.imageprocess.ImageProcessRenderEngine")?.let { engineClass ->
            val sdCardMethod: Method? = runCatching {
                engineClass.declaredMethods.firstOrNull {
                    it.name == "nativeLoadTextureBySdCard" && it.parameterCount == 2
                }?.apply { isAccessible = true }
            }.getOrNull()

            if (sdCardMethod != null) {
                engineClass.declaredMethods
                    .filter { it.name == "nativeLoadTextureByAssets" && it.parameterCount == 3 }
                    .forEach { method ->
                        ctx.hookSafe(
                            group = GROUP,
                            targetLabel = "ImageProcessRenderEngine.nativeLoadTextureByAssets",
                            executable = method,
                            detail = detail,
                        ) { chain ->
                            val assetPath = chain.getArg(1) as? String
                            if (matchesSlot(assetPath) && lutFile.exists()) {
                                runCatching {
                                    sdCardMethod.invoke(chain.thisObject, chain.getArg(0), lutPath)
                                }.getOrElse { chain.proceed() }
                            } else {
                                chain.proceed()
                            }
                        }
                    }
            }

            val initSdCardMethod: Method? = runCatching {
                engineClass.declaredMethods.firstOrNull {
                    it.name == "nativeInitEffectBySdCard" && it.parameterCount == 5
                }?.apply { isAccessible = true }
            }.getOrNull()

            if (initSdCardMethod != null) {
                engineClass.declaredMethods
                    .filter { it.name == "nativeInitEffectByAssets" && it.parameterCount == 6 }
                    .forEach { method ->
                        ctx.hookSafe(
                            group = GROUP,
                            targetLabel = "ImageProcessRenderEngine.nativeInitEffectByAssets",
                            executable = method,
                            detail = detail,
                        ) { chain ->
                            val p3 = chain.getArg(3) as? String
                            val p4 = chain.getArg(4) as? String
                            if ((matchesSlot(p3) || matchesSlot(p4)) && lutFile.exists()) {
                                val r3 = if (matchesSlot(p3)) lutPath else p3
                                val r4 = if (matchesSlot(p4)) lutPath else p4
                                runCatching {
                                    initSdCardMethod.invoke(
                                        chain.thisObject,
                                        chain.getArg(0),
                                        chain.getArg(1),
                                        chain.getArg(2),
                                        r3,
                                        r4,
                                    )
                                }.getOrElse { chain.proceed() }
                            } else {
                                chain.proceed()
                            }
                        }
                    }
            }
        }

        // 2. Java GL RenderNode BitmapUtils.decodeBitmapFromAssetFile / createImageFromAssetsFile
        listOf(
            "com.vivo.rendernodes.utils.BitmapUtils",
            "com.vivo.vmediakit.motioneffect.camera.util.BitmapUtil",
            "com.android.camera.additionnew.filter.MovieLutAddition",
        ).forEach { fqcn ->
            val clazz = ctx.findClassOrNull(fqcn) ?: return@forEach
            clazz.declaredMethods
                .filter {
                    (it.name == "decodeBitmapFromAssetFile" || it.name == "createImageFromAssetsFile") &&
                        it.parameterCount == 2 &&
                        !Modifier.isAbstract(it.modifiers) &&
                        it.parameterTypes[0] == Context::class.java &&
                        it.parameterTypes[1] == String::class.java
                }
                .forEach { method ->
                    ctx.hookSafe(
                        group = GROUP,
                        targetLabel = "${clazz.simpleName}.${method.name}",
                        executable = method,
                        detail = detail,
                    ) { chain ->
                        val assetPath = chain.getArg(1) as? String
                        if (matchesSlot(assetPath)) {
                            BitmapFactory.decodeFile(lutPath) ?: chain.proceed()
                        } else {
                            chain.proceed()
                        }
                    }
                }
        }
    }

    private fun ensureCustomCubeLutFile(dataDir: String, pngBase64: String): File? = runCatching {
        val dir = File(File(dataDir, "cache"), "z10cam_luts")
        if (!dir.exists()) dir.mkdirs()
        val hash = Integer.toHexString(pngBase64.hashCode())
        val file = File(dir, "custom_cube_$hash.png")
        if (file.exists() && file.length() > 512L) return file

        // Remove older cached custom LUT files to avoid wasting cache space
        dir.listFiles()?.forEach { old ->
            if (old.name.startsWith("custom_cube_") && old.name != file.name) {
                old.delete()
            }
        }

        val bytes = Base64.decode(pngBase64, Base64.DEFAULT)
        if (bytes.size < 256) return null
        val tmp = File(dir, "${file.name}.tmp")
        FileOutputStream(tmp).use { it.write(bytes) }
        if (!tmp.renameTo(file)) {
            FileOutputStream(file).use { it.write(bytes) }
            tmp.delete()
        }
        file
    }.getOrNull()

    private fun ensureBuiltinLutFile(dataDir: String, profile: BuiltinProfile): File? = runCatching {
        val dir = File(File(dataDir, "cache"), "z10cam_luts")
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, profile.fileName)
        if (file.exists() && file.length() > 1024L) {
            return file
        }

        val size = 32
        val width = size * size // 1024
        val height = size       // 32
        val pixels = IntArray(width * height)

        val scale = 1.0f / (size - 1).toFloat()
        for (b in 0 until size) {
            val bf = b * scale
            val xOff = b * size
            for (g in 0 until size) {
                val gf = g * scale
                val rowOff = g * width + xOff
                for (r in 0 until size) {
                    val rf = r * scale
                    val rgb = when (profile) {
                        BuiltinProfile.LEICA_AUTHENTIC -> transformLeicaAuthentic(rf, gf, bf)
                        BuiltinProfile.LEICA_VIBRANT -> transformLeicaVibrant(rf, gf, bf)
                        BuiltinProfile.LEICA_MONO_HC -> transformLeicaMonochromeHC(rf, gf, bf)
                        BuiltinProfile.RICOH_GR_POS -> transformRicohGrPositive(rf, gf, bf)
                        BuiltinProfile.KODAK_PORTRA_400 -> transformKodakPortra400(rf, gf, bf)
                    }
                    pixels[rowOff + r] = rgb
                }
            }
        }

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            bmp.setPixels(pixels, 0, width, 0, 0, width, height)
            val tmp = File(dir, "${profile.fileName}.tmp")
            FileOutputStream(tmp).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            if (!tmp.renameTo(file)) {
                FileOutputStream(file).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
                tmp.delete()
            }
        } finally {
            bmp.recycle()
        }
        file
    }.getOrNull()

    private fun transformLeicaAuthentic(rIn: Float, gIn: Float, bIn: Float): Int {
        var r = filmicCurve(rIn, contrast = 1.18f, shadowCrush = 0.032f, highlightRoll = 0.965f)
        var g = filmicCurve(gIn, contrast = 1.17f, shadowCrush = 0.030f, highlightRoll = 0.960f)
        var b = filmicCurve(bIn, contrast = 1.16f, shadowCrush = 0.022f, highlightRoll = 0.955f)

        val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
        val shadowWeight = (1f - luma).pow(2.4f)
        val midWeight = 4f * luma * (1f - luma)
        r += midWeight * 0.022f - shadowWeight * 0.014f
        g += midWeight * 0.008f - shadowWeight * 0.005f
        b += shadowWeight * 0.024f - midWeight * 0.016f

        val greenExcess = (g - maxOf(r, b)).coerceAtLeast(0f)
        g -= greenExcess * 0.14f
        r += greenExcess * 0.06f

        val redExcess = (r - maxOf(g, b)).coerceAtLeast(0f)
        r += redExcess * 0.07f
        g -= redExcess * 0.03f

        val sat = 0.95f + 0.10f * midWeight
        val l2 = 0.2126f * r + 0.7152f * g + 0.0722f * b
        r = l2 + (r - l2) * sat
        g = l2 + (g - l2) * sat
        b = l2 + (b - l2) * sat
        return packArgb(r, g, b)
    }

    private fun transformLeicaVibrant(rIn: Float, gIn: Float, bIn: Float): Int {
        var r = filmicCurve(rIn, contrast = 1.12f, shadowCrush = 0.010f, highlightRoll = 0.992f)
        var g = filmicCurve(gIn, contrast = 1.12f, shadowCrush = 0.010f, highlightRoll = 0.990f)
        var b = filmicCurve(bIn, contrast = 1.11f, shadowCrush = 0.008f, highlightRoll = 0.992f)

        val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
        val midWeight = 4f * luma * (1f - luma)

        r += midWeight * 0.014f
        g += midWeight * 0.008f
        val blueExcess = (b - maxOf(r, g)).coerceAtLeast(0f)
        b += blueExcess * 0.09f
        g += blueExcess * 0.03f

        val sat = 1.16f - 0.12f * luma.pow(2f)
        r = luma + (r - luma) * sat
        g = luma + (g - luma) * sat
        b = luma + (b - luma) * sat
        return packArgb(r, g, b)
    }

    private fun transformLeicaMonochromeHC(rIn: Float, gIn: Float, bIn: Float): Int {
        val rawY = (0.38f * rIn + 0.50f * gIn + 0.12f * bIn).coerceIn(0f, 1f)
        val y = filmicCurve(rawY, contrast = 1.38f, shadowCrush = 0.036f, highlightRoll = 0.985f)
        val cool = (1f - y) * 0.010f
        return packArgb(y - cool * 0.4f, y, y + cool)
    }

    /**
     * Ricoh GR Positive Film:
     * Cult street-photography slide film look — crisp deep blacks, rich turquoise/cyan skies,
     * punchy warm golds & terracotta reds with tactile micro-contrast.
     */
    private fun transformRicohGrPositive(rIn: Float, gIn: Float, bIn: Float): Int {
        var r = filmicCurve(rIn, contrast = 1.24f, shadowCrush = 0.042f, highlightRoll = 0.975f)
        var g = filmicCurve(gIn, contrast = 1.22f, shadowCrush = 0.038f, highlightRoll = 0.972f)
        var b = filmicCurve(bIn, contrast = 1.20f, shadowCrush = 0.028f, highlightRoll = 0.968f)

        val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
        val shadowWeight = (1f - luma).pow(2.2f)
        val midWeight = 4f * luma * (1f - luma)

        // Deep cool-cyan shadows + warm golden highlights
        r += midWeight * 0.018f - shadowWeight * 0.022f
        g += shadowWeight * 0.008f + midWeight * 0.004f
        b += shadowWeight * 0.026f - midWeight * 0.018f

        // Shift blues subtly toward Ricoh cyan-teal & deepen foliage
        val blueExcess = (b - maxOf(r, g)).coerceAtLeast(0f)
        g += blueExcess * 0.10f
        b += blueExcess * 0.05f

        val greenExcess = (g - maxOf(r, b)).coerceAtLeast(0f)
        g -= greenExcess * 0.10f
        b += greenExcess * 0.05f

        val sat = 1.12f - 0.10f * shadowWeight
        val l2 = 0.2126f * r + 0.7152f * g + 0.0722f * b
        r = l2 + (r - l2) * sat
        g = l2 + (g - l2) * sat
        b = l2 + (b - l2) * sat
        return packArgb(r, g, b)
    }

    /**
     * Kodak Portra 400:
     * Iconic negative film look — lifted airy shadows (no harsh black crush), creamy warm
     * peach/golden skin tones, gentle pastel highlight roll-off, softly muted emerald greens.
     */
    private fun transformKodakPortra400(rIn: Float, gIn: Float, bIn: Float): Int {
        // Gentle low-contrast negative film toe (lifted blacks ~0.024) + creamy highlight roll
        var r = filmicCurve(rIn, contrast = 1.04f, shadowCrush = 0.0f, highlightRoll = 0.968f) * 0.976f + 0.024f
        var g = filmicCurve(gIn, contrast = 1.03f, shadowCrush = 0.0f, highlightRoll = 0.962f) * 0.978f + 0.022f
        var b = filmicCurve(bIn, contrast = 1.02f, shadowCrush = 0.0f, highlightRoll = 0.950f) * 0.975f + 0.025f

        val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
        val midWeight = 4f * luma * (1f - luma)
        val highWeight = luma.pow(2.0f)

        // Creamy sunlit amber highlights + soft flattering warm skin midtones
        r += midWeight * 0.024f + highWeight * 0.012f
        g += midWeight * 0.012f + highWeight * 0.008f
        b -= midWeight * 0.018f + highWeight * 0.010f

        // Soften digital greens toward warm olive-sage (classic Portra foliage)
        val greenExcess = (g - maxOf(r, b)).coerceAtLeast(0f)
        g -= greenExcess * 0.16f
        r += greenExcess * 0.09f

        val sat = 0.94f + 0.06f * midWeight
        val l2 = 0.2126f * r + 0.7152f * g + 0.0722f * b
        r = l2 + (r - l2) * sat
        g = l2 + (g - l2) * sat
        b = l2 + (b - l2) * sat
        return packArgb(r, g, b)
    }

    private fun filmicCurve(x: Float, contrast: Float, shadowCrush: Float, highlightRoll: Float): Float {
        val c = x.coerceIn(0f, 1f)
        val centered = (c - 0.46f) * contrast + 0.46f
        val smooth = c * c * (3f - 2f * c)
        val blended = centered * 0.72f + smooth * 0.28f
        val withToe = ((blended - shadowCrush) / (1f - shadowCrush)).coerceIn(0f, 1f)
        return if (withToe > 0.85f) {
            val t = (withToe - 0.85f) / 0.15f
            (0.85f + (highlightRoll - 0.85f) * (1f - (1f - t) * (1f - t))).coerceIn(0f, 1f)
        } else {
            withToe
        }
    }

    private fun packArgb(r: Float, g: Float, b: Float): Int {
        val ri = (r.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        val gi = (g.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        val bi = (b.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }
}
