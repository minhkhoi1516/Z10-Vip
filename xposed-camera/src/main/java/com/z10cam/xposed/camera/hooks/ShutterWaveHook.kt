package com.z10cam.xposed.camera.hooks

import android.view.View
import com.z10cam.xposed.camera.HookContext
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * Tier 1 Safe Hooks for Shutter Button UX:
 * 1. iQOO Z11 Turbo Animated Sound Wave Shutter (Visual-Only, NO Microphone!):
 *    Triggers native BaseBottomBar orange shutter ring & VSoundWaveView animation strictly
 *    in the UI layer without activating VoiceCaptureAddition / IWakeupManager mic listener,
 *    plus custom wave bar color and custom bar count.
 * 2. Floating Shutter Button unlock (isSupportFloatShutterButton).
 */
object ShutterWaveHook {

    private const val GROUP = "Shutter UX"
    private const val BUCKET_SETTING_MGR = "shutter_setting_mgr"

    private val inShutterIconSetup = ThreadLocal.withInitial { false }

    @Volatile
    private var fieldSettingManager: Field? = null

    @Volatile
    private var fieldShutterButton: Field? = null

    @Volatile
    private var fieldShutterVoiceBg: Field? = null

    @Volatile
    private var methodShowShutterVoiceBg: Method? = null

    @Volatile
    private var methodIsShutterLoadingIcon: Method? = null

    @Volatile
    private var cachedWaveViewClass: Class<*>? = null

    @Volatile
    private var methodSetAutoRefreshColor: Method? = null

    @Volatile
    private var methodSetFollowSystemColor: Method? = null

    @Volatile
    private var methodSetSoundWaveColor: Method? = null

    @Volatile
    private var methodSetSoundWaveNumber: Method? = null

    @Volatile
    private var methodGetCurrentModuleId: Method? = null

    @Volatile
    private var methodGetModuleId: Method? = null

    fun apply(ctx: HookContext) {
        val cfg = ctx.config

        if (cfg.floatShutterUnlock) {
            ctx.hookFeatureConstant(
                group = GROUP,
                methodName = "isSupportFloatShutterButton",
                constantValue = true,
                includeManager = false,
                deoptimizeCallers = false,
            )
        }

        if (!cfg.shutterWaveVisualOnly) return

        val baseBottomBar = ctx.findClassOrNull(
            "com.android.camera.ui.commonui.bottommoduleui.BaseBottomBar",
        )
        if (baseBottomBar == null) {
            ctx.logWarn("BaseBottomBar not found — skipping Sound Wave Shutter hook")
            return
        }

        fieldSettingManager = findFieldRecursive(baseBottomBar, "mSettingManager")
        fieldShutterButton = findFieldRecursive(baseBottomBar, "mShutterButton")
        fieldShutterVoiceBg = findFieldRecursive(baseBottomBar, "mShutterVoiceBg")
        methodShowShutterVoiceBg = runCatching {
            baseBottomBar.getDeclaredMethod("showShutterVoiceBg", Boolean::class.javaPrimitiveType).apply {
                isAccessible = true
            }
        }.getOrNull()
        methodIsShutterLoadingIcon = runCatching {
            baseBottomBar.getDeclaredMethod("isShutterLoadingIcon", Int::class.javaPrimitiveType).apply {
                isAccessible = true
            }
        }.getOrNull()

        // 1. Hook BaseBottomBar.isShutterVoiceOn() -> true in photo-style modes only (mic stays OFF)
        runCatching {
            val isVoiceOn = baseBottomBar.getDeclaredMethod("isShutterVoiceOn")
            ctx.hookSafe(
                group = GROUP,
                targetLabel = "BaseBottomBar.isShutterVoiceOn",
                executable = isVoiceOn,
                detail = "visual-only (no mic)",
            ) { chain ->
                val target = chain.thisObject
                if (target != null && isPhotoStyleModule(target)) {
                    true
                } else {
                    chain.proceed()
                }
            }
        }

        // 2. Wrap BaseBottomBar.setShutterButtonIcon so native orange voice ring drawable is selected
        baseBottomBar.declaredMethods
            .filter { it.name == "setShutterButtonIcon" && !Modifier.isAbstract(it.modifiers) }
            .forEach { method ->
                ctx.hookSafe(
                    group = GROUP,
                    targetLabel = "BaseBottomBar.setShutterButtonIcon",
                    executable = method,
                    detail = "orange ring visual trigger",
                ) { chain ->
                    val target = chain.thisObject
                    val enableScope = target != null && isPhotoStyleModule(target)
                    val prev = inShutterIconSetup.get() ?: false
                    if (enableScope) inShutterIconSetup.set(true)
                    try {
                        chain.proceed()
                    } finally {
                        if (prev) inShutterIconSetup.set(true) else inShutterIconSetup.remove()
                    }
                }
            }

        // 3. Wrap ShutterAnimator.u() (restores shutter icon after capture) with same visual-only scope
        ctx.findClassOrNull("com.android.camera.ui.commonui.ShutterAnimator")?.let { animClass ->
            animClass.declaredMethods
                .filter { it.name == "u" && it.parameterCount == 0 && !Modifier.isAbstract(it.modifiers) }
                .forEach { method ->
                    ctx.hookSafe(
                        group = GROUP,
                        targetLabel = "ShutterAnimator.u",
                        executable = method,
                        detail = "post-capture ring keep",
                    ) { chain ->
                        val prev = inShutterIconSetup.get() ?: false
                        inShutterIconSetup.set(true)
                        try {
                            chain.proceed()
                        } finally {
                            if (prev) inShutterIconSetup.set(true) else inShutterIconSetup.remove()
                        }
                    }
                }
        }

        // 4. Scoped intercept on SettingManager.getSettingValueFromKey ONLY during shutter icon setup
        hookScopedVoiceSettingLookup(ctx)

        // 5. Hook BaseBottomBar.showShutterVoiceBg(boolean) to apply custom wave color & bar count
        methodShowShutterVoiceBg?.let { showBgMethod ->
            ctx.hookSafe(
                group = GROUP,
                targetLabel = "BaseBottomBar.showShutterVoiceBg",
                executable = showBgMethod,
                detail = "color=#${Integer.toHexString(cfg.shutterWaveColorArgb)}, bars=${cfg.shutterWaveBarCount}",
            ) { chain ->
                val result = chain.proceed()
                val show = (chain.getArg(0) as? Boolean) ?: false
                val target = chain.thisObject
                if (show && target != null) {
                    applyCustomWaveStyling(target, cfg.shutterWaveColorArgb, cfg.shutterWaveBarCount)
                }
                result
            }
        }

        // 6. Safety fallback in BaseBottomBar.updateButtonIcon: ensure VSoundWaveView starts in photo modes
        baseBottomBar.declaredMethods
            .filter { it.name == "updateButtonIcon" && !Modifier.isAbstract(it.modifiers) }
            .forEach { method ->
                ctx.hookSafe(
                    group = GROUP,
                    targetLabel = "BaseBottomBar.updateButtonIcon",
                    executable = method,
                    detail = "ensure wave visible",
                ) { chain ->
                    val result = chain.proceed()
                    val target = chain.thisObject ?: return@hookSafe result
                    val args = chain.args
                    if (args.isNotEmpty()) {
                        val viewArg = args[0]
                        val shutterBtn = runCatching { fieldShutterButton?.get(target) }.getOrNull()
                        val resId = args.getOrNull(1) as? Int
                        val isLoading = if (resId != null && methodIsShutterLoadingIcon != null) {
                            runCatching { methodIsShutterLoadingIcon?.invoke(target, resId) as? Boolean }
                                .getOrDefault(false) == true
                        } else {
                            false
                        }
                        if (viewArg != null && viewArg === shutterBtn && !isLoading && isPhotoStyleModule(target)) {
                            val waveView = runCatching { fieldShutterVoiceBg?.get(target) as? View }.getOrNull()
                            if (waveView != null && waveView.visibility != View.VISIBLE) {
                                runCatching { methodShowShutterVoiceBg?.invoke(target, true) }
                            } else if (waveView != null) {
                                applyCustomWaveStyling(target, cfg.shutterWaveColorArgb, cfg.shutterWaveBarCount)
                            }
                        }
                    }
                    result
                }
            }
    }

    private fun hookScopedVoiceSettingLookup(ctx: HookContext) {
        val settingManagerCandidates = listOf(
            "com.android.camera.setting.SettingManager",
            "com.android.camera.setting.impl.SettingManager",
        )
        var hooked = false
        for (fqcn in settingManagerCandidates) {
            val clazz = ctx.findClassOrNull(fqcn) ?: continue
            clazz.declaredMethods
                .filter { it.name == "getSettingValueFromKey" && !Modifier.isAbstract(it.modifiers) }
                .forEach { method ->
                    ctx.hookSafe(
                        group = GROUP,
                        targetLabel = "${clazz.simpleName}.getSettingValueFromKey",
                        executable = method,
                        detail = "scoped to shutter UI only",
                    ) { chain ->
                        if (inShutterIconSetup.get() != true) {
                            return@hookSafe chain.proceed()
                        }
                        val key = chain.getArg(0) as? String
                        val orig = chain.proceed()
                        if (key != null && key.contains("voice", ignoreCase = true)) {
                            when (orig) {
                                is Boolean -> true
                                is String -> "1"
                                else -> orig
                            }
                        } else {
                            orig
                        }
                    }
                    hooked = true
                }
            if (hooked) break
        }

        // If SettingManager class name differs, locate via cached DexKit (0ms on warm boots)
        if (!hooked) {
            val found = ctx.resolveCachedOrDexKit(BUCKET_SETTING_MGR) { bridge ->
                bridge.findMethod {
                    searchPackages("com.android.camera.setting")
                    matcher {
                        name = "getSettingValueFromKey"
                        paramCount(1..2)
                    }
                }.take(4).mapNotNull { md ->
                    runCatching { md.getMethodInstance(ctx.classLoader) }.getOrNull()
                }.filter { !Modifier.isAbstract(it.modifiers) && !it.declaringClass.isInterface }
            }
            for (exec in found) {
                val m = exec as? Method ?: continue
                ctx.hookSafe(
                    group = GROUP,
                    targetLabel = "${m.declaringClass.simpleName}.getSettingValueFromKey",
                    executable = m,
                    detail = "cached scoped shutter UI",
                ) { chain ->
                    if (inShutterIconSetup.get() != true) {
                        return@hookSafe chain.proceed()
                    }
                    val key = chain.getArg(0) as? String
                    val orig = chain.proceed()
                    if (key != null && key.contains("voice", ignoreCase = true)) {
                        when (orig) {
                            is Boolean -> true
                            is String -> "1"
                            else -> orig
                        }
                    } else {
                        orig
                    }
                }
            }
        }
    }

    private fun applyCustomWaveStyling(baseBottomBar: Any, colorArgb: Int, barCount: Int) {
        runCatching {
            val waveView = fieldShutterVoiceBg?.get(baseBottomBar) as? View ?: return
            val waveClass = waveView.javaClass
            if (cachedWaveViewClass !== waveClass) {
                methodSetAutoRefreshColor = runCatching {
                    waveClass.getMethod("setShouldAutoRefreshModeColor", Int::class.javaPrimitiveType)
                }.getOrNull()
                methodSetFollowSystemColor = runCatching {
                    waveClass.getMethod("setIsFollowSystemColor", Boolean::class.javaPrimitiveType)
                }.getOrNull()
                methodSetSoundWaveColor = runCatching {
                    waveClass.getMethod("setSoundWaveColor", Int::class.javaPrimitiveType)
                }.getOrNull()
                methodSetSoundWaveNumber = runCatching {
                    waveClass.getMethod("setSoundWaveNumber", Int::class.javaPrimitiveType)
                }.getOrNull()
                cachedWaveViewClass = waveClass
            }
            runCatching { methodSetAutoRefreshColor?.invoke(waveView, 0) }
            runCatching { methodSetFollowSystemColor?.invoke(waveView, false) }
            runCatching { methodSetSoundWaveColor?.invoke(waveView, colorArgb) }
            if (barCount in 3..9) {
                runCatching { methodSetSoundWaveNumber?.invoke(waveView, barCount) }
            }
            waveView.invalidate()
        }
    }

    private fun isPhotoStyleModule(baseBottomBar: Any): Boolean {
        return runCatching {
            val settingMgr = fieldSettingManager?.get(baseBottomBar) ?: return true
            val getCurMod = methodGetCurrentModuleId ?: settingMgr.javaClass
                .getMethod("getCurrentModuleId")
                .also { methodGetCurrentModuleId = it }
            val moduleIdObj = getCurMod.invoke(settingMgr) ?: return true
            val getModId = methodGetModuleId ?: moduleIdObj.javaClass
                .getMethod("getModuleId")
                .also { methodGetModuleId = it }
            val moduleId = getModId.invoke(moduleIdObj) as? String ?: return true
            val lower = moduleId.lowercase()
            val isVideo = lower.contains("video") ||
                lower.contains("vlog") ||
                lower.contains("movie") ||
                lower.contains("double_vision") ||
                lower.contains("dolly") ||
                lower.contains("slow") ||
                lower.contains("fast")
            !isVideo
        }.getOrDefault(true)
    }

    private fun findFieldRecursive(clazz: Class<*>, name: String): Field? {
        var cur: Class<*>? = clazz
        while (cur != null && cur != Any::class.java) {
            runCatching {
                return cur.getDeclaredField(name).apply { isAccessible = true }
            }
            cur = cur.superclass
        }
        return null
    }
}
