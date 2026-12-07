package com.z10cam.xposed.gallery.hooks

import com.z10cam.xposed.gallery.GalleryHookContext

/**
 * Unlocks Vivo Album's Flagship AI Photo Editor capabilities on PD2453:
 * - AI Erase & Repair: Circle Erase, Glare/Reflection Removal, Shadow/Moiré Removal, ID Privacy, Recovery
 * - AI Expand & Creative: AI Expand, Magic Move, AI Style, AI Best Face, Old Photo Color, AI Cutout, Dynamic Stickers
 * - AI Ultra Clear & Portrait: Ultra Clear 3.0, UHD SuperRes, 200MP HD, Night Portrait, New AI Light, Custom Beauty, Beauty Transfer
 *
 * Strictly hooks only 0-arg / boolean capability checks (never int-bitmask photo predicates),
 * so every AI tool only triggers on compatible images without crashes.
 */
object GalleryAiEditorHook {

    private const val GROUP_ERASE = "AlbumAiErase"
    private const val GROUP_EXPAND = "AlbumAiCreative"
    private const val GROUP_CLARITY = "AlbumAiClarity"

    private const val CLASS_PE_UTILS = "com.vivo.photoeditormodule.tools.PEUtils"
    private const val CLASS_EDITOR_FUNC = "com.vivo.photoeditormodule.util.v"
    private const val CLASS_AI_SERVICE = "com.vivo.aiservice.b"
    private const val CLASS_BEST_FACE = "com.vivo.commonlibrary.utils.b"
    private const val CLASS_AI_ENHANCE = "com.vivo.commonlibrary.utils.d"
    private const val CLASS_AI_CUT = "com.vivo.commonlibrary.utils.e"
    private const val CLASS_AI_FIVE_SENSES = "com.vivo.commonlibrary.utils.h"
    private const val CLASS_VAS_STUDIO = "com.vivo.commonlibrary.vasswitch.VASSwitchAIGCStudio"
    private const val CLASS_VAS_SEASONS = "com.vivo.commonlibrary.vasswitch.VASSwitchAIGCSeasons"
    private const val CLASS_VAS_SCENERY = "com.vivo.commonlibrary.vasswitch.VASSwitchAIGCScenery"
    private const val CLASS_VAS_TRAVEL = "com.vivo.commonlibrary.vasswitch.c"
    private const val CLASS_COMMON_BBK = "com.vivo.commonlibrary.bbk.c"
    private const val CLASS_BEST_PHOTO = "com.android.gallery3d.vivo.bestphoto.l"
    private const val CLASS_MIGRATE_UTIL = "com.vivo.photoeditormodule.beautymigrate.MigrateUtil"
    private const val CLASS_HIGH_RES = "zg.a"
    private const val CLASS_UHD_SR = "zg.e"

    fun apply(ctx: GalleryHookContext) {
        val cfg = ctx.config

        if (cfg.aiEraseAndRepair) {
            var count = 0
            count += ctx.hookMethodConstant(GROUP_ERASE, CLASS_PE_UTILS, "isSupportCircleSelectionRepair", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_ERASE, CLASS_PE_UTILS, "isSupportStageReflectionRepair", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_ERASE, CLASS_PE_UTILS, "isSupportStageReflectionRepairLight", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_ERASE, CLASS_PE_UTILS, "isSupportRmShadow", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_ERASE, CLASS_PE_UTILS, "isSupportRemoveMoire", true, paramCount = 0)
            // Hook ONLY 0-arg and (boolean) overloads — leave (int) / (int, boolean) bitmask checks untouched!
            count += ctx.hookMethodConstant(GROUP_ERASE, CLASS_PE_UTILS, "isSupportLicensePrivacy", true, paramCount = 0)
            count += ctx.hookMethodConstant(
                GROUP_ERASE,
                CLASS_PE_UTILS,
                "isSupportLicensePrivacy",
                true,
                paramCount = 1,
                requiredFirstParam = Boolean::class.javaPrimitiveType,
            )
            count += ctx.hookMethodConstant(GROUP_ERASE, CLASS_EDITOR_FUNC, "isSupportRecoveryEx", true, paramCount = 0)
            ctx.logInfo("AI Erase & Repair suite: $count hooks active")
        }

        if (cfg.aiExpandAndMagicMove) {
            var count = 0
            count += ctx.hookMethodConstant(GROUP_EXPAND, CLASS_PE_UTILS, "isSupportAIExpand", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_EXPAND, CLASS_PE_UTILS, "isSupportStageMagicMove", true, paramCount = 0)
            // Hook ONLY 0-arg isSupportOldPhotoColor() — leave (int) photo-bitmask check untouched!
            count += ctx.hookMethodConstant(GROUP_EXPAND, CLASS_PE_UTILS, "isSupportOldPhotoColor", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_EXPAND, CLASS_AI_SERVICE, "isSupportStageMagicMove", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_EXPAND, CLASS_AI_SERVICE, "isSupportOldPhotoColorization", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_EXPAND, CLASS_BEST_FACE, "isSupportAIBestFace", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_EXPAND, CLASS_AI_CUT, "isDeviceSupportAICut", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_EXPAND, CLASS_COMMON_BBK, "isSupportAIStyle", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_EXPAND, CLASS_EDITOR_FUNC, "isSupportAICutEx", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_EXPAND, CLASS_EDITOR_FUNC, "isSupportDynamicSticker", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_EXPAND, CLASS_BEST_PHOTO, "supportBestPhoto", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_EXPAND, CLASS_VAS_STUDIO, "isPlatformSupport", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_EXPAND, CLASS_VAS_SEASONS, "isPlatformSupport", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_EXPAND, CLASS_VAS_SCENERY, "isPlatformSupport", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_EXPAND, CLASS_VAS_TRAVEL, "isPlatformSupport", true, paramCount = 0)
            ctx.logInfo("AI Expand, Magic Move & Creative suite: $count hooks active")
        }

        if (cfg.aiUltraClearAndPortrait) {
            var count = 0
            count += ctx.hookMethodConstant(GROUP_CLARITY, CLASS_PE_UTILS, "isSupportUltraClear", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_CLARITY, CLASS_PE_UTILS, "isSupportUltraClear3_0", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_CLARITY, CLASS_PE_UTILS, "isSupportNightPortrait", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_CLARITY, CLASS_PE_UTILS, "isSupportNewAILight", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_CLARITY, CLASS_AI_ENHANCE, "a", true, paramCount = 0, requiredReturnType = Boolean::class.javaPrimitiveType)
            count += ctx.hookMethodConstant(GROUP_CLARITY, CLASS_AI_ENHANCE, "isDeviceSupportAIEnhance", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_CLARITY, CLASS_COMMON_BBK, "isSupportCustomBeauty", true, paramCount = 0)
            count += ctx.hookMethodConstant(
                GROUP_CLARITY,
                CLASS_COMMON_BBK,
                "isSupportCustomBeauty",
                true,
                paramCount = 1,
                requiredFirstParam = Boolean::class.javaPrimitiveType,
            )
            count += ctx.hookMethodConstant(GROUP_CLARITY, CLASS_COMMON_BBK, "isSupportLocalModeCustomBeauty", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_CLARITY, CLASS_COMMON_BBK, "isSupportAIGCTexture", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_CLARITY, CLASS_AI_FIVE_SENSES, "isDeviceSupportAIFiveSenses", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_CLARITY, CLASS_MIGRATE_UTIL, "supportBeautyMigrate", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_CLARITY, CLASS_EDITOR_FUNC, "isSupportBeautybody", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_CLARITY, CLASS_HIGH_RES, "support200MHighResolution", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_CLARITY, CLASS_UHD_SR, "isSupporUHDSuperResolution", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_CLARITY, CLASS_UHD_SR, "isSupportSuperResolutionPQE", true, paramCount = 0)
            ctx.logInfo("AI Ultra Clear 3.0 & Portrait Studio suite: $count hooks active")
        }
    }
}
