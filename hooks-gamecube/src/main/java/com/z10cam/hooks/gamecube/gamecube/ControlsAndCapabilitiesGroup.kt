package com.z10cam.hooks.gamecube.gamecube

import android.content.Context
import android.provider.Settings
import com.z10cam.hooks.gamecube.GameCubeHookGroup
import com.z10cam.hooks.gamecube.GameCubeLiveConfig
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method

/**
 * com.vivo.gamecube:assistantui (PD2453)
 * Verified PD2453 Controls, Game Custom Sound EQ, Adreno GPU Driver/AutoVRS Panel,
 * Esports / KPL Mode (cleanly hooked via electronic.a without touching isOverSeas c0()),
 * Night Vision + Tyndall, Voice Changer (change_voice + SpecialVoice + type=4),
 * SuperTouch/SuperGyroscope, and GlobalTouch Max (1,7,7,7).
 */
class ControlsAndCapabilitiesGroup(
    module: XposedModule,
    classLoader: ClassLoader,
    configStore: GameCubeLiveConfig,
    private val context: Context,
) : GameCubeHookGroup("ControlsCapabilities", module, classLoader, configStore) {

    private var supportListEval: Method? = null
    private var superTouchCheck: Method? = null
    private var superGyroUiCheck: Method? = null
    private var soundGameLookup: Method? = null
    private var soundBlacklistCheck: Method? = null

    // Verified PD2453 methods in com.vivo.common.a & GameAssistant helpers
    private var electronicIsSupport: Method? = null // com.vivo.gameassistant.electronic.a.e()
    private var electronicIsGameWhitelisted: Method? = null // com.vivo.gameassistant.electronic.a.d()
    private var commonIsAutoVrs: Method? = null // com.vivo.common.a.L(Context)
    private var commonIsAiVrs: Method? = null // com.vivo.common.a.K(Context)
    private var e0IsGameAutoVrs: Method? = null // com.vivo.gameassistant.utils.e0.f0(Context)
    private var e0IsGameGpuPanel: Method? = null // com.vivo.gameassistant.utils.e0.b0(String)
    // Adreno GPU Control profile donor fallback (ProfileIOUtils / ProfileManager / a)
    private var gpuProfileIoOpen: Method? = null // ProfileIOUtils.e(Context, String, boolean)
    private var gpuProfileLoadObj: Method? = null // com.qti.acg.gpuprofile_manager.a.g(Context, String)
    private var gpuProfileGetList: Method? = null // ProfileManager.b(Context, String)
    // Refresh Rate Option 3 (High 120-144Hz) Guard (ta.a / ta.c)
    private var rrGetInstance: Method? = null // ta.a.c()
    private var rrShiftMode: Method? = null // ta.a.k(RefreshRateType)
    private var rrSetLastSystemMode: Method? = null // ta.a.j(String, RefreshRateType)
    private var rrSetCachedMode: Method? = null // ta.a.g(RefreshRateType)
    private var rrInitMode: Method? = null // ta.c.d()
    private var rrRecoverMode: Method? = null // ta.c.h()
    private var rrEnumFps120: Any? = null
    private var rrEnumIntelligent: Any? = null
    private var rrEnumUnknown: Any? = null
    private var rrEnumFps60: Any? = null
    private var rrEnumStandard: Any? = null
    private var commonIsSuperGyro: Method? = null // com.vivo.common.a.E1(Context)
    private var commUtilsSuperGyro: Method? = null // com.vivo.common.utils.l.J2()
    private var commonIsNightVision: Method? = null // com.vivo.common.a.h1()
    private var commonIsTyndall: Method? = null // com.vivo.common.a.X0()
    private var commonIsGameCustomSound: Method? = null // com.vivo.common.a.J0(Context)
    private var commonIsSoundEnhance: Method? = null // com.vivo.common.a.B1()
    private var commonIsChangeVoice: Method? = null // com.vivo.common.a.u0(Context)
    private var commonIsSpecialVoice: Method? = null // com.vivo.common.a.C1(Context)
    private var voiceHelperGetModes: Method? = null // v8.b.e()
    private var voiceHelperParseModes: Method? = null // v8.b.f(String)
    private var managerGetInstance: Method? = null
    private var managerGetCurrentPkg: Method? = null

    private val inDonorLookup = ThreadLocal<Boolean>()
    private val inGpuDonorLookup = ThreadLocal<Boolean>()
    private val inRrGuard = ThreadLocal<Boolean>()
    private val inVoiceRewrite = ThreadLocal<Boolean>()
    @Volatile
    private var savedTouchBackup: String? = null
    @Volatile
    private var lastTouchApplied = false

    override fun preflight(): Boolean {
        val e8bCls = loadClassOrNull("e8.b") ?: return false
        val c8bCls = loadClassOrNull("c8.b") ?: return false
        supportListEval = findMethodOrNull(e8bCls, "f", String::class.java, String::class.java, c8bCls) ?: return false

        superTouchCheck = loadClassOrNull("com.vivo.common.gamemanipulation.a")
            ?.let { findMethodOrNull(it, "b", String::class.java) }
        superGyroUiCheck = loadClassOrNull("com.vivo.gameassistant.gamemanipulation.e")
            ?.let { findMethodOrNull(it, "h", String::class.java) }
        soundGameLookup = loadClassOrNull("com.vivo.gameassistant.gamecustomsound.f")
            ?.let { findMethodOrNull(it, "a", String::class.java) }
        soundBlacklistCheck = loadClassOrNull("com.vivo.gameassistant.gamecustomsound.b")
            ?.let { findMethodOrNull(it, "e", String::class.java) }

        loadClassOrNull("com.vivo.gameassistant.electronic.a")?.let { elCls ->
            electronicIsSupport = findMethodOrNull(elCls, "e")
            electronicIsGameWhitelisted = findMethodOrNull(elCls, "d")
        }

        val commonCls = loadClassOrNull("com.vivo.common.a")
        if (commonCls != null) {
            commonIsAutoVrs = findMethodOrNull(commonCls, "L", Context::class.java)
            commonIsAiVrs = findMethodOrNull(commonCls, "K", Context::class.java)
            commonIsSuperGyro = findMethodOrNull(commonCls, "E1", Context::class.java)
            commonIsNightVision = findMethodOrNull(commonCls, "h1")
            commonIsTyndall = findMethodOrNull(commonCls, "X0")
            commonIsGameCustomSound = findMethodOrNull(commonCls, "J0", Context::class.java)
            commonIsSoundEnhance = findMethodOrNull(commonCls, "B1")
            commonIsChangeVoice = findMethodOrNull(commonCls, "u0", Context::class.java)
            commonIsSpecialVoice = findMethodOrNull(commonCls, "C1", Context::class.java)
        }

        val e0Cls = loadClassOrNull("com.vivo.gameassistant.utils.e0")
        if (e0Cls != null) {
            e0IsGameAutoVrs = findMethodOrNull(e0Cls, "f0", Context::class.java)
            e0IsGameGpuPanel = findMethodOrNull(e0Cls, "b0", String::class.java)
        }

        // Adreno GPU Control ProfileIOUtils / ProfileManager donor profile lookup
        gpuProfileIoOpen = loadClassOrNull("com.qti.acg.gpuprofile_manager.ProfileIOUtils")
            ?.let { findMethodOrNull(it, "e", Context::class.java, String::class.java, Boolean::class.javaPrimitiveType!!) }
        gpuProfileLoadObj = loadClassOrNull("com.qti.acg.gpuprofile_manager.a")
            ?.let { findMethodOrNull(it, "g", Context::class.java, String::class.java) }
        gpuProfileGetList = loadClassOrNull("com.qti.acg.gpuprofile_manager.ProfileManager")
            ?.let { findMethodOrNull(it, "b", Context::class.java, String::class.java) }

        // OriginOS 6 Refresh Rate Option 3 (High 120-144Hz) Guard
        val rrTypeCls = loadClassOrNull("com.vivo.gameassistant.homegui.sideslide.panels.performance.refreshrate.RefreshRateType")
        if (rrTypeCls != null) {
            rrEnumFps120 = enumConstantOrNull(rrTypeCls, "FPS120")
            rrEnumIntelligent = enumConstantOrNull(rrTypeCls, "INTELLIGENT")
            rrEnumUnknown = enumConstantOrNull(rrTypeCls, "UNKNOWN")
            rrEnumFps60 = enumConstantOrNull(rrTypeCls, "FPS60")
            rrEnumStandard = enumConstantOrNull(rrTypeCls, "FPS_STANDARD")
            loadClassOrNull("ta.a")?.let { helperCls ->
                rrGetInstance = findMethodOrNull(helperCls, "c")
                rrShiftMode = findMethodOrNull(helperCls, "k", rrTypeCls)
                rrSetLastSystemMode = findMethodOrNull(helperCls, "j", String::class.java, rrTypeCls)
                rrSetCachedMode = findMethodOrNull(helperCls, "g", rrTypeCls)
            }
            loadClassOrNull("ta.c")?.let { ctrlCls ->
                rrInitMode = findMethodOrNull(ctrlCls, "d")
                rrRecoverMode = findMethodOrNull(ctrlCls, "h")
            }
        }

        commUtilsSuperGyro = loadClassOrNull("com.vivo.common.utils.l")?.let { findMethodOrNull(it, "J2") }

        val voiceCls = loadClassOrNull("v8.b")
        if (voiceCls != null) {
            voiceHelperGetModes = findMethodOrNull(voiceCls, "e")
            voiceHelperParseModes = findMethodOrNull(voiceCls, "f", String::class.java)
        }

        val mgrCls = loadClassOrNull("com.vivo.gameassistant.p")
        if (mgrCls != null) {
            managerGetInstance = findMethodOrNull(mgrCls, "V")
            managerGetCurrentPkg = findMethodOrNull(mgrCls, "O0")
        }
        return true
    }

    override fun onInstall() {
        // 1. ConfiguredFunction whitelist bypass (global + per-game rules)
        hook(supportListEval!!) { chain ->
            val cfg = configStore.current()
            if (cfg.masterEnabled) {
                val funcName = chain.getArg(0) as? String
                val pkg = chain.getArg(1) as? String
                val rule = if (!pkg.isNullOrEmpty()) cfg.rules[pkg] else null
                if (funcName != null) {
                    val allow = when (funcName) {
                        "game_manipulation_touch", "game_manipulation_gyroscope" ->
                            rule?.unlockTouchAndGyro == true || rule?.unlockSuperGyroscope == true
                        "super_touch" -> rule?.unlockSuperTouch == true
                        "game_custom_sound_for_version_1",
                        "game_custom_sound_for_version_2",
                        "super_audio" -> cfg.unlockAudioEqGlobal || rule?.unlockAudioEq == true
                        "display_settings",
                        "game_filter_org_pic_mode",
                        "game_filter_for_iris",
                        "game_filter_v2" -> cfg.unlockNightVision || rule?.unlockVisualEnhance == true
                        "change_voice", "voice_highlighting" -> cfg.unlockVoiceChanger
                        "competition_mode", "game_manipulation_competition_param" ->
                            cfg.unlockEsportsGlobal || rule?.unlockEsportsMode == true
                        "auto_resolution" -> cfg.unlockGpuControlGlobal || rule?.unlockGpuDriverControl == true
                        else -> false
                    }
                    if (allow) return@hook true
                }
            }
            chain.proceed()
        }

        // 2. SuperTouch & SuperGyroscope
        superTouchCheck?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                val pkg = chain.getArg(0) as? String
                if (cfg.masterEnabled && !pkg.isNullOrEmpty() && cfg.rules[pkg]?.unlockSuperTouch == true) {
                    return@hook true
                }
                chain.proceed()
            }
        }
        superGyroUiCheck?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                val pkg = chain.getArg(0) as? String
                val rule = if (!pkg.isNullOrEmpty()) cfg.rules[pkg] else null
                if (cfg.masterEnabled && rule != null && (rule.unlockTouchAndGyro || rule.unlockSuperGyroscope)) {
                    return@hook true
                }
                chain.proceed()
            }
        }
        commonIsSuperGyro?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && currentRule()?.unlockSuperGyroscope == true) return@hook true
                chain.proceed()
            }
        }
        commUtilsSuperGyro?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && currentRule()?.unlockSuperGyroscope == true) return@hook true
                chain.proceed()
            }
        }

        // 3. Esports / KPL Competition Mode (hooks electronic.a directly, preserving CN isOverSeas()!)
        electronicIsSupport?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && (cfg.unlockEsportsGlobal || currentRule()?.unlockEsportsMode == true)) {
                    return@hook true
                }
                chain.proceed()
            }
        }
        electronicIsGameWhitelisted?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && (cfg.unlockEsportsGlobal || currentRule()?.unlockEsportsMode == true)) {
                    return@hook true
                }
                chain.proceed()
            }
        }

        // 4. Adreno 825 GPU Driver Control & AutoVRS (GpuPanelView + ProfileManager)
        commonIsAutoVrs?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && (cfg.unlockGpuControlGlobal || currentRule()?.unlockGpuDriverControl == true)) {
                    return@hook true
                }
                chain.proceed()
            }
        }
        commonIsAiVrs?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && (cfg.unlockGpuControlGlobal || currentRule()?.unlockGpuDriverControl == true)) {
                    return@hook true
                }
                chain.proceed()
            }
        }
        e0IsGameAutoVrs?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && (cfg.unlockGpuControlGlobal || currentRule()?.unlockGpuDriverControl == true)) {
                    return@hook true
                }
                chain.proceed()
            }
        }
        e0IsGameGpuPanel?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                val pkg = (chain.getArg(0) as? String)?.takeIf { it.isNotEmpty() } ?: currentForegroundPkg()
                if (cfg.masterEnabled && (cfg.unlockGpuControlGlobal || (!pkg.isNullOrEmpty() && cfg.rules[pkg]?.unlockGpuDriverControl == true))) {
                    return@hook true
                }
                chain.proceed()
            }
        }

        // 4b. Adreno GPU Control Donor Profile Fallback (fixes empty GPU options for non-whitelisted games!)
        gpuProfileIoOpen?.let { m ->
            hook(m) { chain ->
                if (inGpuDonorLookup.get() == true) return@hook chain.proceed()
                val ctx = chain.getArg(0) as? Context
                val pkg = chain.getArg(1) as? String
                val isAsset = chain.getArg(2) as? Boolean ?: false
                val original = runCatching { chain.proceed() }.getOrNull()
                if (original != null) return@hook original
                if (ctx != null && !pkg.isNullOrEmpty() && pkg != AUDIO_DONOR_PKG && isGpuControlUnlockedFor(pkg)) {
                    inGpuDonorLookup.set(true)
                    try {
                        val donor1 = runCatching { m.invoke(null, ctx, AUDIO_DONOR_PKG, isAsset) }.getOrNull()
                        if (donor1 != null) return@hook donor1
                        if (!isAsset) {
                            val donorAsset = runCatching { m.invoke(null, ctx, AUDIO_DONOR_PKG, true) }.getOrNull()
                            if (donorAsset != null) return@hook donorAsset
                        }
                    } finally {
                        inGpuDonorLookup.remove()
                    }
                }
                null
            }
        }
        gpuProfileLoadObj?.let { m ->
            hook(m) { chain ->
                if (inGpuDonorLookup.get() == true) return@hook chain.proceed()
                val ctx = chain.getArg(0) as? Context
                val pkg = chain.getArg(1) as? String
                val original = runCatching { chain.proceed() }.getOrNull()
                if (original != null) return@hook original
                if (ctx != null && !pkg.isNullOrEmpty() && pkg != AUDIO_DONOR_PKG && isGpuControlUnlockedFor(pkg)) {
                    inGpuDonorLookup.set(true)
                    try {
                        val donor = runCatching { m.invoke(null, ctx, AUDIO_DONOR_PKG) }.getOrNull()
                        if (donor != null) return@hook donor
                    } finally {
                        inGpuDonorLookup.remove()
                    }
                }
                null
            }
        }
        gpuProfileGetList?.let { m ->
            hook(m) { chain ->
                if (inGpuDonorLookup.get() == true) return@hook chain.proceed()
                val ctx = chain.getArg(0) as? Context
                val pkg = chain.getArg(1) as? String
                val original = runCatching { chain.proceed() as? List<*> }.getOrNull()
                if (!original.isNullOrEmpty()) return@hook original
                if (ctx != null && !pkg.isNullOrEmpty() && pkg != AUDIO_DONOR_PKG && isGpuControlUnlockedFor(pkg)) {
                    inGpuDonorLookup.set(true)
                    try {
                        val donor = runCatching { m.invoke(null, ctx, AUDIO_DONOR_PKG) as? List<*> }.getOrNull()
                        if (!donor.isNullOrEmpty()) return@hook donor
                    } finally {
                        inGpuDonorLookup.remove()
                    }
                }
                original
            }
        }

        // 4c. OriginOS 6 Refresh Rate Option 3 (High 120-144Hz) Guard
        // Mode 1: Restore Option 3 (120-144Hz) when exiting games instead of reverting to Smart (1)
        // Mode 2: Force Option 3 (120-144Hz) globally AND inside games (blocks Smart/60Hz downgrades)
        rrSetLastSystemMode?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                val mode = cfg.refreshRatePolicyMode
                val target = chain.getArg(1)
                if (cfg.masterEnabled && mode >= 1 && rrEnumFps120 != null && isDowngradeRefreshType(target)) {
                    val pkg = chain.getArg(0) as? String
                    if (inRrGuard.get() != true) {
                        inRrGuard.set(true)
                        try {
                            return@hook m.invoke(chain.thisObject, pkg, rrEnumFps120)
                        } catch (_: Throwable) {
                        } finally {
                            inRrGuard.remove()
                        }
                    }
                }
                chain.proceed()
            }
        }
        rrShiftMode?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                val mode = cfg.refreshRatePolicyMode
                val target = chain.getArg(0)
                if (cfg.masterEnabled && mode == 2 && rrEnumFps120 != null && isDowngradeRefreshType(target)) {
                    enforceOption3Global()
                    return@hook null
                }
                chain.proceed()
            }
        }
        rrInitMode?.let { m ->
            hook(m) { chain ->
                val res = chain.proceed()
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.refreshRatePolicyMode == 2) {
                    enforceOption3Global()
                }
                res
            }
        }
        rrRecoverMode?.let { m ->
            hook(m) { chain ->
                val res = chain.proceed()
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.refreshRatePolicyMode >= 1) {
                    enforceOption3Global()
                }
                res
            }
        }

        // 5. Game Custom Sound EQ donor fallback + Super Audio + Sound Enhance
        soundGameLookup?.let { m ->
            hook(m) { chain ->
                if (inDonorLookup.get() == true) return@hook chain.proceed()
                val original = chain.proceed()
                if (original != null) return@hook original
                val cfg = configStore.current()
                val pkg = chain.getArg(0) as? String
                val rule = if (!pkg.isNullOrEmpty()) cfg.rules[pkg] else null
                if (cfg.masterEnabled && !pkg.isNullOrEmpty() && pkg != AUDIO_DONOR_PKG &&
                    (cfg.unlockAudioEqGlobal || rule?.unlockAudioEq == true)
                ) {
                    inDonorLookup.set(true)
                    return@hook try {
                        soundGameLookup?.invoke(chain.thisObject, AUDIO_DONOR_PKG)
                    } catch (_: Throwable) {
                        null
                    } finally {
                        inDonorLookup.remove()
                    }
                }
                null
            }
        }
        soundBlacklistCheck?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                val pkg = chain.getArg(0) as? String
                val rule = if (!pkg.isNullOrEmpty()) cfg.rules[pkg] else null
                if (cfg.masterEnabled && (cfg.unlockAudioEqGlobal || rule?.unlockAudioEq == true)) {
                    return@hook true
                }
                chain.proceed()
            }
        }
        commonIsGameCustomSound?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.unlockAudioEqGlobal) return@hook true
                chain.proceed()
            }
        }
        commonIsSoundEnhance?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.unlockAudioEqGlobal) return@hook true
                chain.proceed()
            }
        }

        // 6. Night Vision & Tyndall Effect
        commonIsNightVision?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.unlockNightVision) return@hook true
                chain.proceed()
            }
        }
        commonIsTyndall?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.unlockNightVision) return@hook true
                chain.proceed()
            }
        }

        // 7. Voice Changer (full voice bank type=4 + SpecialVoice + change_voice whitelist bypass)
        commonIsChangeVoice?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.unlockVoiceChanger) return@hook true
                chain.proceed()
            }
        }
        commonIsSpecialVoice?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.unlockVoiceChanger) return@hook true
                chain.proceed()
            }
        }
        if (voiceHelperGetModes != null && voiceHelperParseModes != null) {
            hook(voiceHelperGetModes!!) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.unlockVoiceChanger && inVoiceRewrite.get() != true) {
                    inVoiceRewrite.set(true)
                    try {
                        val res = voiceHelperParseModes!!.invoke(chain.thisObject, "magicvoice_exist:state=true;type=4")
                        if (res != null) return@hook res
                    } catch (_: Throwable) {
                    } finally {
                        inVoiceRewrite.remove()
                    }
                }
                chain.proceed()
            }
        }

        // 8. Global Touch Max (1,7,7,7) via vts_game_para_adjust with automatic backup & restore on OFF
        configStore.addChangeListener { syncGlobalTouch(it.masterEnabled && it.globalTouchMax) }
        val initCfg = configStore.current()
        syncGlobalTouch(initCfg.masterEnabled && initCfg.globalTouchMax)
    }

    private fun syncGlobalTouch(enable: Boolean) {
        if (enable == lastTouchApplied) return
        runCatching {
            val cr = context.contentResolver
            if (enable) {
                val cur = Settings.System.getString(cr, "vts_game_para_adjust")
                if (savedTouchBackup == null && !cur.isNullOrBlank() && cur != "1,7,7,7") {
                    savedTouchBackup = cur
                }
                Settings.System.putString(cr, "vts_game_para_adjust", "1,7,7,7")
                lastTouchApplied = true
            } else {
                val restore = savedTouchBackup ?: "0,3,3,3"
                Settings.System.putString(cr, "vts_game_para_adjust", restore)
                lastTouchApplied = false
            }
        }
    }

    private fun currentForegroundPkg(): String? = runCatching {
        val mgr = managerGetInstance?.invoke(null) ?: return null
        managerGetCurrentPkg?.invoke(mgr) as? String
    }.getOrNull()

    private fun currentRule() = currentForegroundPkg()?.let { configStore.current().rules[it] }

    private fun isGpuControlUnlockedFor(pkg: String): Boolean {
        val cfg = configStore.current()
        if (!cfg.masterEnabled) return false
        return cfg.unlockGpuControlGlobal || cfg.rules[pkg]?.unlockGpuDriverControl == true
    }

    private fun isDowngradeRefreshType(type: Any?): Boolean =
        type == null || type == rrEnumIntelligent || type == rrEnumUnknown || type == rrEnumFps60 || type == rrEnumStandard

    private fun enforceOption3Global() {
        runCatching {
            Settings.Global.putInt(context.contentResolver, "vivo_screen_refresh_rate_mode", 120)
        }
        runCatching {
            val helper = rrGetInstance?.invoke(null)
            if (helper != null && rrEnumFps120 != null) {
                rrSetCachedMode?.invoke(helper, rrEnumFps120)
            }
        }
    }

    private fun enumConstantOrNull(enumCls: Class<*>, name: String): Any? = runCatching {
        enumCls.enumConstants?.firstOrNull { (it as? Enum<*>)?.name == name }
    }.getOrNull()

    companion object {
        private const val AUDIO_DONOR_PKG = "com.tencent.tmgp.pubgmhd"
    }
}
