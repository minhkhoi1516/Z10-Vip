package com.z10cam.xposed.gallery.hooks

import com.z10cam.core.model.HookEntryState
import com.z10cam.xposed.gallery.GalleryHookContext
import java.lang.reflect.Modifier

/**
 * Selectively unlocks verified PD2453-safe feature switches inside Vivo Album's master
 * `CommonSwitchDataManager.getUnifiedSwitch(...)` gate.
 *
 * Strictly ignores Fold-only (`500020`), payment (`100054`), low-end reduce-motion (`100026`),
 * and overseas-commercial (`100062`) switches so PD2453 stays 100% crash-free.
 */
object GallerySwitchHook {

    private const val GROUP = "AlbumSwitch"
    private const val CLASS_SWITCH_MANAGER = "com.vivo.commonlibrary.configs.CommonSwitchDataManager"

    fun apply(ctx: GalleryHookContext) {
        val cfg = ctx.config
        val enabledCodes = buildSet {
            if (cfg.zeissXSeriesWatermarks) {
                add("500001") // ZEISS watermark
                add("100028") // Custom brand frames
                add("100039") // Watermark 5.0 / 7.0 engine
                add("100052") // Flagship custom model frames
            }
            if (cfg.flagshipFilmFilters) {
                add("500017") // All bit film styles (Leica, Fuji CC/NC, Ricoh GR, Kodak 5207)
                add("100049") // Filter popup window
            }
            if (cfg.aiEraseAndRepair) {
                add("500004") // AI Circle-to-Erase
                add("500005") // AI Glare Reduction
                add("500008") // AI Reflection Removal
                add("500018") // AI License / ID Privacy Mosaic
                add("100001") // AI Photo Recovery / Unblur
                add("100002") // AI Shadow Removal
                add("100009") // AI Screen Moiré Removal
            }
            if (cfg.aiExpandAndMagicMove) {
                add("500006") // AI Image Expand
                add("500009") // AI Magic Move
                add("500002") // AI Old Photo Colorization
                add("500003") // AI Best Group Photo
                add("500016") // AI Best Face
                add("100004") // AI Smart Cutout Ex
                add("100035") // AIGC Studio
                add("100037") // AIGC Four Seasons
                add("100038") // AIGC Scenery
                add("100048") // AIGC Travel Scenery
                add("100058") // AI Smart Composition / Cut
                add("100066") // Dynamic Stickers
                add("100068") // AI Style Transfer
            }
            if (cfg.aiUltraClearAndPortrait) {
                add("500007") // AI Ultra Clear 3.0
                add("500011") // AI Ultra Clear
                add("500012") // High-Res Super Resolution
                add("100003") // AI Makeup / Beauty Transfer
                add("100006") // AI Night Portrait
                add("100010") // AI Body Shaping
                add("100051") // 200MP Original Quality
                add("100055") // Custom AI Beauty
                add("100056") // Local Model Custom Beauty
                add("100059") // AI Super Clarity
                add("100060") // AI Facial Features / ID Portrait
                add("100061") // AIGC Texture Beauty
            }
            if (cfg.livePhotoAndAudioAi) {
                add("100023") // LivePhoto Edit v1
                add("100043") // LivePhoto Edit v2
                add("100044") // Stage Video Audio Noise Reduction
                add("500010") // LivePhoto Circle Erase
                add("500013") // LivePhoto AI Audio Eraser
                add("500015") // HEIF Photo Editor support
            }
            if (cfg.proHdrLogAndVideo) {
                add("100013") // HDR10+ / HDR2SDR transcode
                add("100033") // Dolby Vision / Video HDR playback
                add("100063") // LOG Video LUT Monitor Mode
                add("100067") // 3D Spatial Photo Parallax Effect
                add("500019") // Timer Silhouette (non-fold)
            }
        }

        val disabledCodes = buildSet {
            if (cfg.removeAiEditWatermark) {
                add("100057") // Disable forced "AI Generated / AI Edited" stamp
            }
        }

        if (enabledCodes.isEmpty() && disabledCodes.isEmpty()) return

        val managerClass = ctx.findClassOrNull(CLASS_SWITCH_MANAGER)
        if (managerClass == null) {
            ctx.recordStatus(GROUP, "CommonSwitchDataManager", HookEntryState.SKIPPED, "Class not found")
            return
        }

        val targetNames = setOf("getUnifiedSwitch", "getUnifiedSwitchExport")
        val declared = runCatching { managerClass.declaredMethods }.getOrNull().orEmpty()
        var hooked = 0
        for (method in declared) {
            if (method.name !in targetNames) continue
            if (Modifier.isAbstract(method.modifiers)) continue
            if (method.returnType != Boolean::class.javaPrimitiveType) continue
            val ok = ctx.hookSafe(
                group = GROUP,
                targetLabel = "CommonSwitchDataManager.${method.name}(${method.parameterCount})",
                executable = method,
                detail = "+${enabledCodes.size} / -${disabledCodes.size} IDs",
            ) { chain ->
                val args = chain.args
                val code1 = args.getOrNull(1) as? String
                if (code1 != null) {
                    if (code1 in enabledCodes) return@hookSafe true
                    if (code1 in disabledCodes) return@hookSafe false
                }
                val code2 = if (args.size >= 3) args[2] as? String else null
                if (code2 != null) {
                    if (code2 in enabledCodes) return@hookSafe true
                    if (code2 in disabledCodes) return@hookSafe false
                }
                chain.proceed()
            }
            if (ok) hooked++
        }
        ctx.logInfo("GallerySwitchHook: $hooked methods hooked (+${enabledCodes.size} / -${disabledCodes.size} verified switch IDs)")
    }
}
