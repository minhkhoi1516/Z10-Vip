package com.z10cam.hooks.origin.rom

import android.content.Context
import android.os.Parcel
import android.os.SystemClock
import android.util.Log
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure-Native 3-OS SurfaceFlinger Animation Engine + True Flagship Thermal Unlock
 * for PD2453 `com.bbk.launcher2` (iQOO Z10 Turbo Pro, OriginOS 6, 144Hz OLED).
 *
 * ZERO Java overlay animations, ZERO `ViewPropertyAnimator` icon loops, ZERO `onDraw` canvas hacks.
 * Hooks 100% into OriginOS 6's real native C++ SurfaceFlinger (`vivo_nrt_service`) and native
 * `DragLayerSpringAnimStrategy` (`Ld/p;.b`) engines:
 *
 * 1. **Layer 1A — Native SurfaceFlinger Window Transition (`WindowTransition.writeToParcel`)**:
 *    Intercepts every `LauncherAppTransition` / `LauncherAppTransition2` / `WindowTransition`
 *    right before Binder IPC sends it to SurfaceFlinger C++, injecting exact 6-axis spring physics
 *    (`centX`, `centY`, `width`, `heightCP`, `alpha`, `radius`), `dyBlur`, alpha handoff, and
 *    hardware `motionBlur` while preserving real touch-flick `startVelocity` and safe convergence floors.
 * 2. **Layer 1B — Native Mid-Flight Spam Reverse (`Lp/l;.<init>(Lapptransition/c;)`)**:
 *    Intercepts parallel mid-flight reverse transitions during rapid app-spam so even interrupted
 *    animations stay 100% authentic in SurfaceFlinger C++ at 144Hz with zero Java overhead.
 * 3. **Layer 1C — Native Workspace / Hotseat / Backdrop 3-Spring Engine (`Lo/i;` -> `Ld/p;.b`)**:
 *    Hooks `Lo/i;.K3`, `L3`, `N3`, `O3` and writes `Lo/i;`'s actual instance fields (`u1..z1`,
 *    `A1..F1`, `K1..P1`, `Q1..V1`) read directly by `DragLayerSpringAnimStrategy.b(Z)`.
 * 4. **Layer 1D — Official `AnimParamProvider` Factories (`Ln/a;.c`, `y`, `a`, `A`, `Lo/i;.A`, `B`)**:
 *    Keeps fallback/helper queries (`wallpaperStartScale`, `blurClarity`, `launcherScale`) in sync.
 * 5. **Layer 2 — Hardware Motion Blur Switch (`Lapptransition/b3;`)**:
 *    HyperOS 4 -> ON (`true`), ColorOS 17 & iOS -> crisp OFF (`false`).
 * 6. **Layer 3 — Fallback Launcher UI Springs** (`SpringAnimationBuilder`, `SpringAnimationHelper`, `SpringForce`).
 * 7. **Layer 4 — True PD2453 Flagship & Anti-Thermal Unlock** (`VivoUpdateMonitor`,
 *    `QuickstepFeatureManager`, `QuickstepFpsManager`).
 */
object LauncherAnimationPresetHook {

    private val installed = AtomicBoolean(false)
    @Volatile
    private var lastAppliedLogMs = 0L

    // Guaranteed-converging minVisiChange floors matching stock OriginOS 6 — SF C++ NEVER stalls.
    private const val SAFE_MIN_VIS_XY = 0.65f
    private const val SAFE_MIN_VIS_WIDTH = 0.65f
    private const val SAFE_MIN_VIS_HCP = 0.008f
    private const val SAFE_MIN_VIS_ALPHA = 0.003f
    private const val SAFE_MIN_VIS_RADIUS = 0.50f
    private const val SAFE_MIN_VIS_BLUR = 0.40f

    data class NativeOsProfile(
        // Native SurfaceFlinger 6-axis spring physics (damping >= 0.82, stiffness >= 190 -> zero hang)
        val centXDamp: Float,
        val centXStiff: Float,
        val centYDamp: Float,
        val centYStiff: Float,
        val widthDamp: Float,
        val widthStiff: Float,
        val hcpDamp: Float,
        val hcpStiff: Float,
        val hcpDelayMs: Int,
        val radiusDamp: Float,
        val radiusStiff: Float,
        val alphaDamp: Float,
        val alphaStiff: Float,
        val alphaDelayMs: Int,
        // Alpha crossfade thresholds
        val openAlphaStart: Float,
        val openAlphaEnd: Float,
        val closeAlphaStart: Float,
        val closeAlphaEnd: Float,
        // Native hardware motion blur & dyBlur
        val motionBlurEnabled: Boolean,
        val blurStartRadius: Float,
        val blurDamp: Float,
        val blurStiff: Float,
        // Native DragLayer (Lo/i; -> Ld/p;.b) 3-spring workspace / hotseat / backdrop depth
        val dragOpenWsTarget: Float,
        val dragOpenWsDamp: Float,
        val dragOpenWsStiff: Float,
        val dragOpenHotseatTarget: Float,
        val dragOpenHotseatDamp: Float,
        val dragOpenHotseatStiff: Float,
        val dragOpenAlphaTarget: Float,
        val dragOpenAlphaDamp: Float,
        val dragOpenAlphaStiff: Float,
        val dragCloseWsStart: Float,
        val dragCloseWsDamp: Float,
        val dragCloseWsStiff: Float,
        val dragCloseHotseatStart: Float,
        val dragCloseHotseatDamp: Float,
        val dragCloseHotseatStiff: Float,
        val dragCloseAlphaStart: Float,
        val dragCloseAlphaDamp: Float,
        val dragCloseAlphaStiff: Float,
        // Fallback Ln/a; wallpaper & clarity properties
        val wallpaperStartScale: Float,
        val wallpaperDamp: Float,
        val wallpaperStiff: Float,
        val blurClarityStart: Float,
        val blurClarityDamp: Float,
        val blurClarityStiff: Float,
        val scaleMinimum: Float,
    )

    data class GenericSpringTuning(
        val stiffnessScale: Float,
        val minStiffness: Float,
        val maxStiffness: Float,
        val dampingRatio: Float,
    )

    private fun profileFor(preset: Int, isOpen: Boolean): NativeOsProfile? = when (preset) {
        // =========================================================================
        // 1. iOS 26 / iOS 27 — Fluid Liquid Elastic Spring
        //    Organic Apple spring response (k=430/405 open, breezy k=255/235 close),
        //    deep glassy workspace sink (1.0 -> 0.83) & elastic rebound, crisp zero-smear motion.
        // =========================================================================
        1 -> if (isOpen) {
            NativeOsProfile(
                centXDamp = 0.86f, centXStiff = 430f,
                centYDamp = 0.86f, centYStiff = 405f,
                widthDamp = 0.90f, widthStiff = 490f,
                hcpDamp = 0.90f, hcpStiff = 530f, hcpDelayMs = 8,
                radiusDamp = 0.92f, radiusStiff = 470f,
                alphaDamp = 0.98f, alphaStiff = 55000f, alphaDelayMs = 0,
                openAlphaStart = 0.02f, openAlphaEnd = 0.28f,
                closeAlphaStart = 0.40f, closeAlphaEnd = 0.88f,
                motionBlurEnabled = false,
                blurStartRadius = 180f, blurDamp = 0.92f, blurStiff = 420f,
                dragOpenWsTarget = 0.83f, dragOpenWsDamp = 0.86f, dragOpenWsStiff = 290f,
                dragOpenHotseatTarget = 0.86f, dragOpenHotseatDamp = 0.86f, dragOpenHotseatStiff = 270f,
                dragOpenAlphaTarget = 0.92f, dragOpenAlphaDamp = 0.92f, dragOpenAlphaStiff = 260f,
                dragCloseWsStart = 0.83f, dragCloseWsDamp = 0.82f, dragCloseWsStiff = 225f,
                dragCloseHotseatStart = 0.86f, dragCloseHotseatDamp = 0.82f, dragCloseHotseatStiff = 210f,
                dragCloseAlphaStart = 0.92f, dragCloseAlphaDamp = 0.92f, dragCloseAlphaStiff = 240f,
                wallpaperStartScale = 1.18f, wallpaperDamp = 0.88f, wallpaperStiff = 155f,
                blurClarityStart = 0.35f, blurClarityDamp = 0.92f, blurClarityStiff = 220f,
                scaleMinimum = 0.18f,
            )
        } else {
            NativeOsProfile(
                centXDamp = 0.84f, centXStiff = 255f,
                centYDamp = 0.84f, centYStiff = 235f,
                widthDamp = 0.86f, widthStiff = 275f,
                hcpDamp = 0.88f, hcpStiff = 295f, hcpDelayMs = 0,
                radiusDamp = 0.90f, radiusStiff = 320f,
                alphaDamp = 0.95f, alphaStiff = 1100f, alphaDelayMs = 48,
                openAlphaStart = 0.02f, openAlphaEnd = 0.28f,
                closeAlphaStart = 0.40f, closeAlphaEnd = 0.88f,
                motionBlurEnabled = false,
                blurStartRadius = 190f, blurDamp = 0.92f, blurStiff = 380f,
                dragOpenWsTarget = 0.83f, dragOpenWsDamp = 0.86f, dragOpenWsStiff = 290f,
                dragOpenHotseatTarget = 0.86f, dragOpenHotseatDamp = 0.86f, dragOpenHotseatStiff = 270f,
                dragOpenAlphaTarget = 0.92f, dragOpenAlphaDamp = 0.92f, dragOpenAlphaStiff = 260f,
                dragCloseWsStart = 0.83f, dragCloseWsDamp = 0.82f, dragCloseWsStiff = 225f,
                dragCloseHotseatStart = 0.86f, dragCloseHotseatDamp = 0.82f, dragCloseHotseatStiff = 210f,
                dragCloseAlphaStart = 0.92f, dragCloseAlphaDamp = 0.92f, dragCloseAlphaStiff = 240f,
                wallpaperStartScale = 1.18f, wallpaperDamp = 0.88f, wallpaperStiff = 145f,
                blurClarityStart = 0.35f, blurClarityDamp = 0.92f, blurClarityStiff = 210f,
                scaleMinimum = 0.18f,
            )
        }

        // =========================================================================
        // 2. ColorOS 17 CN — Zero-Overshoot Silk + 2.5x Open/Close Asymmetry + Heavy Frost
        //    Strict critically/over-damped (ζ=1.06..1.10, ZERO bounce), swift decisive Open,
        //    iconic velvety 2.5x slower Close glide with late alpha handoff (95ms) & rich frost.
        // =========================================================================
        2 -> if (isOpen) {
            NativeOsProfile(
                centXDamp = 1.06f, centXStiff = 560f,
                centYDamp = 1.06f, centYStiff = 535f,
                widthDamp = 1.08f, widthStiff = 620f,
                hcpDamp = 1.08f, hcpStiff = 680f, hcpDelayMs = 20,
                radiusDamp = 1.06f, radiusStiff = 640f,
                alphaDamp = 1.06f, alphaStiff = 85000f, alphaDelayMs = 0,
                openAlphaStart = 0.04f, openAlphaEnd = 0.36f,
                closeAlphaStart = 0.64f, closeAlphaEnd = 0.95f,
                motionBlurEnabled = false,
                blurStartRadius = 380f, blurDamp = 1.06f, blurStiff = 290f,
                dragOpenWsTarget = 0.87f, dragOpenWsDamp = 1.08f, dragOpenWsStiff = 220f,
                dragOpenHotseatTarget = 0.89f, dragOpenHotseatDamp = 1.08f, dragOpenHotseatStiff = 210f,
                dragOpenAlphaTarget = 0.86f, dragOpenAlphaDamp = 1.08f, dragOpenAlphaStiff = 180f,
                dragCloseWsStart = 0.87f, dragCloseWsDamp = 1.10f, dragCloseWsStiff = 145f,
                dragCloseHotseatStart = 0.89f, dragCloseHotseatDamp = 1.10f, dragCloseHotseatStiff = 140f,
                dragCloseAlphaStart = 0.86f, dragCloseAlphaDamp = 1.08f, dragCloseAlphaStiff = 160f,
                wallpaperStartScale = 1.13f, wallpaperDamp = 1.08f, wallpaperStiff = 115f,
                blurClarityStart = 0.16f, blurClarityDamp = 1.08f, blurClarityStiff = 160f,
                scaleMinimum = 0.20f,
            )
        } else {
            NativeOsProfile(
                centXDamp = 1.08f, centXStiff = 205f,
                centYDamp = 1.08f, centYStiff = 190f,
                widthDamp = 1.08f, widthStiff = 215f,
                hcpDamp = 1.08f, hcpStiff = 230f, hcpDelayMs = 8,
                radiusDamp = 1.06f, radiusStiff = 255f,
                alphaDamp = 1.06f, alphaStiff = 1300f, alphaDelayMs = 95,
                openAlphaStart = 0.04f, openAlphaEnd = 0.36f,
                closeAlphaStart = 0.64f, closeAlphaEnd = 0.95f,
                motionBlurEnabled = false,
                blurStartRadius = 350f, blurDamp = 1.06f, blurStiff = 360f,
                dragOpenWsTarget = 0.87f, dragOpenWsDamp = 1.08f, dragOpenWsStiff = 220f,
                dragOpenHotseatTarget = 0.89f, dragOpenHotseatDamp = 1.08f, dragOpenHotseatStiff = 210f,
                dragOpenAlphaTarget = 0.86f, dragOpenAlphaDamp = 1.08f, dragOpenAlphaStiff = 180f,
                dragCloseWsStart = 0.87f, dragCloseWsDamp = 1.10f, dragCloseWsStiff = 145f,
                dragCloseHotseatStart = 0.89f, dragCloseHotseatDamp = 1.10f, dragCloseHotseatStiff = 140f,
                dragCloseAlphaStart = 0.86f, dragCloseAlphaDamp = 1.08f, dragCloseAlphaStiff = 160f,
                wallpaperStartScale = 1.13f, wallpaperDamp = 1.08f, wallpaperStiff = 110f,
                blurClarityStart = 0.16f, blurClarityDamp = 1.08f, blurClarityStiff = 155f,
                scaleMinimum = 0.20f,
            )
        }

        // =========================================================================
        // 3. HyperOS 4 — Decoupled Parabolic Arc + Hardware Motion Blur + Energetic Rebound
        //    Width/hcp/radius snap rapidly (k=500..700) while centX/centY curve smoothly
        //    (k=265/200 on Close -> true sweeping parabolic arc!) + native motion blur ON.
        //    Guaranteed fast convergence (k >= 200, ζ >= 0.83, minVis >= 0.65) -> ZERO exit freeze.
        // =========================================================================
        3 -> if (isOpen) {
            NativeOsProfile(
                centXDamp = 0.88f, centXStiff = 450f,
                centYDamp = 0.86f, centYStiff = 395f,
                widthDamp = 0.96f, widthStiff = 640f,
                hcpDamp = 0.96f, hcpStiff = 700f, hcpDelayMs = 12,
                radiusDamp = 0.95f, radiusStiff = 610f,
                alphaDamp = 0.96f, alphaStiff = 115000f, alphaDelayMs = 0,
                openAlphaStart = 0.01f, openAlphaEnd = 0.22f,
                closeAlphaStart = 0.22f, closeAlphaEnd = 0.72f,
                motionBlurEnabled = true,
                blurStartRadius = 240f, blurDamp = 0.92f, blurStiff = 520f,
                dragOpenWsTarget = 0.89f, dragOpenWsDamp = 0.85f, dragOpenWsStiff = 320f,
                dragOpenHotseatTarget = 0.91f, dragOpenHotseatDamp = 0.85f, dragOpenHotseatStiff = 300f,
                dragOpenAlphaTarget = 0.95f, dragOpenAlphaDamp = 0.90f, dragOpenAlphaStiff = 290f,
                dragCloseWsStart = 0.89f, dragCloseWsDamp = 0.80f, dragCloseWsStiff = 245f,
                dragCloseHotseatStart = 0.91f, dragCloseHotseatDamp = 0.80f, dragCloseHotseatStiff = 230f,
                dragCloseAlphaStart = 0.95f, dragCloseAlphaDamp = 0.88f, dragCloseAlphaStiff = 260f,
                wallpaperStartScale = 1.16f, wallpaperDamp = 0.86f, wallpaperStiff = 180f,
                blurClarityStart = 0.42f, blurClarityDamp = 0.90f, blurClarityStiff = 260f,
                scaleMinimum = 0.22f,
            )
        } else {
            NativeOsProfile(
                centXDamp = 0.84f, centXStiff = 265f,
                centYDamp = 0.83f, centYStiff = 200f,
                widthDamp = 0.96f, widthStiff = 520f,
                hcpDamp = 0.95f, hcpStiff = 500f, hcpDelayMs = 0,
                radiusDamp = 0.96f, radiusStiff = 550f,
                alphaDamp = 0.92f, alphaStiff = 1800f, alphaDelayMs = 18,
                openAlphaStart = 0.01f, openAlphaEnd = 0.22f,
                closeAlphaStart = 0.22f, closeAlphaEnd = 0.72f,
                motionBlurEnabled = true,
                blurStartRadius = 220f, blurDamp = 0.92f, blurStiff = 480f,
                dragOpenWsTarget = 0.89f, dragOpenWsDamp = 0.85f, dragOpenWsStiff = 320f,
                dragOpenHotseatTarget = 0.91f, dragOpenHotseatDamp = 0.85f, dragOpenHotseatStiff = 300f,
                dragOpenAlphaTarget = 0.95f, dragOpenAlphaDamp = 0.90f, dragOpenAlphaStiff = 290f,
                dragCloseWsStart = 0.89f, dragCloseWsDamp = 0.80f, dragCloseWsStiff = 245f,
                dragCloseHotseatStart = 0.91f, dragCloseHotseatDamp = 0.80f, dragCloseHotseatStiff = 230f,
                dragCloseAlphaStart = 0.95f, dragCloseAlphaDamp = 0.88f, dragCloseAlphaStiff = 260f,
                wallpaperStartScale = 1.16f, wallpaperDamp = 0.84f, wallpaperStiff = 165f,
                blurClarityStart = 0.42f, blurClarityDamp = 0.88f, blurClarityStiff = 240f,
                scaleMinimum = 0.22f,
            )
        }

        else -> null
    }

    private fun genericTuningFor(preset: Int): GenericSpringTuning? = when (preset) {
        1 -> GenericSpringTuning(1.12f, 260f, 620f, 0.86f) // iOS 26/27 elastic
        2 -> GenericSpringTuning(0.95f, 200f, 560f, 1.08f) // ColorOS 17 zero-overshoot silk
        3 -> GenericSpringTuning(1.04f, 220f, 580f, 0.84f) // HyperOS 4 lively arc
        else -> null
    }

    // Cached reflection handles for Lp/p; (SpringModelData) & Lp/j; (RectAnimData)
    private class SfSpringHandles(classLoader: ClassLoader) {
        private fun field(cls: Class<*>?, name: String): Field? = cls?.let {
            runCatching { it.getDeclaredField(name).apply { isAccessible = true } }.getOrNull()
        }

        val clsPP = runCatching { Class.forName("p.p", false, classLoader) }.getOrNull()
        val ppStart = field(clsPP, "b")
        val ppEnd = field(clsPP, "c")
        val ppDelay = field(clsPP, "d")
        val ppDamp = field(clsPP, "e")
        val ppStiff = field(clsPP, "f")
        val ppMinVis = field(clsPP, "g")

        val clsPJ = runCatching { Class.forName("p.j", false, classLoader) }.getOrNull()
        val pjCentX = field(clsPJ, "c")
        val pjCentY = field(clsPJ, "d")
        val pjWidth = field(clsPJ, "e")
        val pjHcp = field(clsPJ, "f")

        val clsTransition = runCatching { Class.forName("apptransition.sfanim.Transition", false, classLoader) }.getOrNull()
        val trIsOpen = field(clsTransition, "d")

        val clsWinTrans = runCatching { Class.forName("apptransition.sfanim.WindowTransition", false, classLoader) }.getOrNull()
        val wtRect = field(clsWinTrans, "q")
        val wtAlpha = field(clsWinTrans, "r")
        val wtRadius = field(clsWinTrans, "s")
        val wtCloseAlphaStart = field(clsWinTrans, "l")
        val wtOpenAlphaStart = field(clsWinTrans, "m")
        val wtMotionBlur = field(clsWinTrans, "o")
        val wtDyBlurEnabled = field(clsWinTrans, "u")
        val wtDyBlur = field(clsWinTrans, "v")

        val clsC = runCatching { Class.forName("apptransition.c", false, classLoader) }.getOrNull()
        val cIsOpen = field(clsC, "c")

        val clsPL = runCatching { Class.forName("p.l", false, classLoader) }.getOrNull()
        val plRect = field(clsPL, "p")
        val plAlpha = field(clsPL, "q")
        val plRadius = field(clsPL, "r")
        val plCloseAlphaStart = field(clsPL, "m")
        val plOpenAlphaStart = field(clsPL, "n")
        val plMotionBlur = field(clsPL, "k")
        val plDyBlurEnabled = field(clsPL, "a")
        val plDyBlur = field(clsPL, "b")

        private fun applySpring(
            pp: Any?,
            damp: Float,
            stiff: Float,
            minVisFloor: Float,
            delayMs: Int? = null,
        ) {
            if (pp == null) return
            ppDamp?.setFloat(pp, damp)
            ppStiff?.setFloat(pp, stiff)
            val curMinVis = ppMinVis?.getFloat(pp) ?: minVisFloor
            ppMinVis?.setFloat(pp, maxOf(curMinVis, minVisFloor))
            if (delayMs != null) {
                ppDelay?.setInt(pp, delayMs)
            }
        }

        private fun applyRectAlphaRadiusBlur(
            rectObj: Any?,
            alphaObj: Any?,
            radiusObj: Any?,
            dyBlurEnabled: Boolean,
            dyBlurObj: Any?,
            p: NativeOsProfile,
        ) {
            if (rectObj != null) {
                applySpring(pjCentX?.get(rectObj), p.centXDamp, p.centXStiff, SAFE_MIN_VIS_XY)
                applySpring(pjCentY?.get(rectObj), p.centYDamp, p.centYStiff, SAFE_MIN_VIS_XY)
                applySpring(pjWidth?.get(rectObj), p.widthDamp, p.widthStiff, SAFE_MIN_VIS_WIDTH)
                applySpring(pjHcp?.get(rectObj), p.hcpDamp, p.hcpStiff, SAFE_MIN_VIS_HCP, p.hcpDelayMs)
            }
            applySpring(alphaObj, p.alphaDamp, p.alphaStiff, SAFE_MIN_VIS_ALPHA, p.alphaDelayMs)
            applySpring(radiusObj, p.radiusDamp, p.radiusStiff, SAFE_MIN_VIS_RADIUS)

            if (dyBlurEnabled && dyBlurObj != null) {
                val startVal = ppStart?.getFloat(dyBlurObj) ?: 0f
                val endVal = ppEnd?.getFloat(dyBlurObj) ?: 0f
                if (startVal > 1f && endVal <= 1f) {
                    ppStart?.setFloat(dyBlurObj, p.blurStartRadius)
                } else if (endVal > 1f && startVal <= 1f) {
                    ppEnd?.setFloat(dyBlurObj, p.blurStartRadius)
                }
                applySpring(dyBlurObj, p.blurDamp, p.blurStiff, SAFE_MIN_VIS_BLUR)
            }
        }

        fun applyToWindowTransition(wt: Any, p: NativeOsProfile): Boolean {
            return runCatching {
                applyRectAlphaRadiusBlur(
                    rectObj = wtRect?.get(wt),
                    alphaObj = wtAlpha?.get(wt),
                    radiusObj = wtRadius?.get(wt),
                    dyBlurEnabled = wtDyBlurEnabled?.getBoolean(wt) == true,
                    dyBlurObj = wtDyBlur?.get(wt),
                    p = p,
                )
                // Preserve special -1f (WIN_TOF_CENTER / island) sentinel values
                val curCloseA = wtCloseAlphaStart?.getFloat(wt) ?: -1f
                if (curCloseA >= 0f) wtCloseAlphaStart?.setFloat(wt, p.closeAlphaStart)
                val curOpenA = wtOpenAlphaStart?.getFloat(wt) ?: -1f
                if (curOpenA >= 0f) wtOpenAlphaStart?.setFloat(wt, p.openAlphaStart)
                wtMotionBlur?.setBoolean(wt, p.motionBlurEnabled)
                true
            }.getOrDefault(false)
        }

        fun applyToReverseParams(pl: Any, p: NativeOsProfile): Boolean {
            return runCatching {
                applyRectAlphaRadiusBlur(
                    rectObj = plRect?.get(pl),
                    alphaObj = plAlpha?.get(pl),
                    radiusObj = plRadius?.get(pl),
                    dyBlurEnabled = plDyBlurEnabled?.getBoolean(pl) == true,
                    dyBlurObj = plDyBlur?.get(pl),
                    p = p,
                )
                val curCloseA = plCloseAlphaStart?.getFloat(pl) ?: -1f
                if (curCloseA >= 0f) plCloseAlphaStart?.setFloat(pl, p.closeAlphaStart)
                val curOpenA = plOpenAlphaStart?.getFloat(pl) ?: -1f
                if (curOpenA >= 0f) plOpenAlphaStart?.setFloat(pl, p.openAlphaStart)
                plMotionBlur?.setBoolean(pl, p.motionBlurEnabled)
                true
            }.getOrDefault(false)
        }
    }

    // Cached reflection handles for Lo/i; DragLayer 3-spring fields read directly by Ld/p;.b(Z)
    private class DragLayerFieldHandles(private val clsOI: Class<*>) {
        private fun f(name: String): Field? = try {
            val fld: Field = clsOI.getDeclaredField(name)
            fld.isAccessible = true
            fld
        } catch (_: Throwable) {
            null
        }

        // Open DragLayer springs: Workspace (u1->v1, A1, B1), Hotseat (w1->x1, C1, D1), BackdropAlpha (y1->z1, E1, F1)
        private val openWsStart = f("u1")
        private val openWsTarget = f("v1")
        private val openWsDamp = f("A1")
        private val openWsStiff = f("B1")
        private val openHotseatStart = f("w1")
        private val openHotseatTarget = f("x1")
        private val openHotseatDamp = f("C1")
        private val openHotseatStiff = f("D1")
        private val openAlphaStart = f("y1")
        private val openAlphaTarget = f("z1")
        private val openAlphaDamp = f("E1")
        private val openAlphaStiff = f("F1")

        // Close DragLayer springs: Workspace (K1->L1, Q1, R1), Hotseat (M1->N1, S1, T1), BackdropAlpha (O1->P1, U1, V1)
        private val closeWsStart = f("K1")
        private val closeWsTarget = f("L1")
        private val closeWsDamp = f("Q1")
        private val closeWsStiff = f("R1")
        private val closeHotseatStart = f("M1")
        private val closeHotseatTarget = f("N1")
        private val closeHotseatDamp = f("S1")
        private val closeHotseatStiff = f("T1")
        private val closeAlphaStart = f("O1")
        private val closeAlphaTarget = f("P1")
        private val closeAlphaDamp = f("U1")
        private val closeAlphaStiff = f("V1")

        fun apply(oi: Any, p: NativeOsProfile) {
            runCatching {
                // Open: always starts at 1.0f, sinks to preset depth
                openWsStart?.setFloat(oi, 1.0f); openWsTarget?.setFloat(oi, p.dragOpenWsTarget)
                openWsDamp?.setFloat(oi, p.dragOpenWsDamp); openWsStiff?.setFloat(oi, p.dragOpenWsStiff)
                openHotseatStart?.setFloat(oi, 1.0f); openHotseatTarget?.setFloat(oi, p.dragOpenHotseatTarget)
                openHotseatDamp?.setFloat(oi, p.dragOpenHotseatDamp); openHotseatStiff?.setFloat(oi, p.dragOpenHotseatStiff)
                openAlphaStart?.setFloat(oi, 1.0f); openAlphaTarget?.setFloat(oi, p.dragOpenAlphaTarget)
                openAlphaDamp?.setFloat(oi, p.dragOpenAlphaDamp); openAlphaStiff?.setFloat(oi, p.dragOpenAlphaStiff)

                // Close: always returns cleanly to 1.0f with preset rebound curve
                closeWsStart?.setFloat(oi, p.dragCloseWsStart); closeWsTarget?.setFloat(oi, 1.0f)
                closeWsDamp?.setFloat(oi, p.dragCloseWsDamp); closeWsStiff?.setFloat(oi, p.dragCloseWsStiff)
                closeHotseatStart?.setFloat(oi, p.dragCloseHotseatStart); closeHotseatTarget?.setFloat(oi, 1.0f)
                closeHotseatDamp?.setFloat(oi, p.dragCloseHotseatDamp); closeHotseatStiff?.setFloat(oi, p.dragCloseHotseatStiff)
                closeAlphaStart?.setFloat(oi, p.dragCloseAlphaStart); closeAlphaTarget?.setFloat(oi, 1.0f)
                closeAlphaDamp?.setFloat(oi, p.dragCloseAlphaDamp); closeAlphaStiff?.setFloat(oi, p.dragCloseAlphaStiff)
            }
        }
    }

    // Cached Ln/a; setter methods for fallback/helper queries (wallpaper zoom, blur clarity, etc.)
    private class ProviderSetters(private val clsNA: Class<*>) {
        private fun f(name: String): Method? = runCatching {
            clsNA.getDeclaredMethod(name, Float::class.javaPrimitiveType).apply { isAccessible = true }
        }.getOrNull()

        private fun j(name: String): Method? = runCatching {
            clsNA.getDeclaredMethod(name, Long::class.javaPrimitiveType).apply { isAccessible = true }
        }.getOrNull()

        val centXDamp = f("Z2"); val centXStiff = f("c3")
        val centYDamp = f("d3"); val centYStiff = f("h3")
        val widthDamp = f("D3"); val widthStiff = f("H3")
        val hcpDamp = f("p3"); val hcpStiff = f("s3"); val hcpDelay = j("q3")
        val radiusDamp = f("i3"); val radiusStiff = f("m3")
        val alphaDamp = f("U2"); val alphaStiff = f("Y2"); val alphaDelay = j("W2")

        val minVisX = f("G1"); val minVisY = f("H1"); val minVisW = f("E3")
        val minVisHcp = f("Q1"); val minVisAlpha = f("V2"); val minVisRadius = f("k3"); val minVisBlur = f("y1")

        val openAlphaStart = f("R2"); val openAlphaEnd = f("Q2")
        val closeAlphaStart = f("J1"); val closeAlphaEnd = f("I1")

        val wpStartScale = f("C3"); val wpDamp = f("A3"); val wpStiff = f("B3")
        val clarityStart = f("w3"); val clarityDamp = f("n3"); val clarityStiff = f("o3")
        val blurOpenStart = f("C1"); val blurOpenEnd = f("A1")
        val blurCloseStart = f("B1"); val blurCloseEnd = f("z1")
        val blurDamp = f("w1"); val blurStiff = f("D1")

        val launcherScaleDamp = f("t3"); val launcherScaleStiff = f("u3"); val scaleMin = f("v3")

        fun apply(target: Any, p: NativeOsProfile, isOpen: Boolean) {
            runCatching {
                centXDamp?.invoke(target, p.centXDamp); centXStiff?.invoke(target, p.centXStiff)
                centYDamp?.invoke(target, p.centYDamp); centYStiff?.invoke(target, p.centYStiff)
                widthDamp?.invoke(target, p.widthDamp); widthStiff?.invoke(target, p.widthStiff)
                hcpDamp?.invoke(target, p.hcpDamp); hcpStiff?.invoke(target, p.hcpStiff)
                hcpDelay?.invoke(target, p.hcpDelayMs.toLong())
                radiusDamp?.invoke(target, p.radiusDamp); radiusStiff?.invoke(target, p.radiusStiff)
                alphaDamp?.invoke(target, p.alphaDamp); alphaStiff?.invoke(target, p.alphaStiff)
                alphaDelay?.invoke(target, p.alphaDelayMs.toLong())

                minVisX?.invoke(target, SAFE_MIN_VIS_XY); minVisY?.invoke(target, SAFE_MIN_VIS_XY)
                minVisW?.invoke(target, SAFE_MIN_VIS_WIDTH); minVisHcp?.invoke(target, SAFE_MIN_VIS_HCP)
                minVisAlpha?.invoke(target, SAFE_MIN_VIS_ALPHA); minVisRadius?.invoke(target, SAFE_MIN_VIS_RADIUS)
                minVisBlur?.invoke(target, SAFE_MIN_VIS_BLUR)

                openAlphaStart?.invoke(target, p.openAlphaStart); openAlphaEnd?.invoke(target, p.openAlphaEnd)
                closeAlphaStart?.invoke(target, p.closeAlphaStart); closeAlphaEnd?.invoke(target, p.closeAlphaEnd)

                wpStartScale?.invoke(target, p.wallpaperStartScale)
                wpDamp?.invoke(target, p.wallpaperDamp); wpStiff?.invoke(target, p.wallpaperStiff)
                clarityStart?.invoke(target, p.blurClarityStart)
                clarityDamp?.invoke(target, p.blurClarityDamp); clarityStiff?.invoke(target, p.blurClarityStiff)
                if (isOpen) {
                    blurOpenStart?.invoke(target, p.blurStartRadius); blurOpenEnd?.invoke(target, 0f)
                } else {
                    blurCloseStart?.invoke(target, p.blurStartRadius); blurCloseEnd?.invoke(target, 0f)
                }
                blurDamp?.invoke(target, p.blurDamp); blurStiff?.invoke(target, p.blurStiff)

                launcherScaleDamp?.invoke(target, if (isOpen) p.dragOpenWsDamp else p.dragCloseWsDamp)
                launcherScaleStiff?.invoke(target, if (isOpen) p.dragOpenWsStiff else p.dragCloseWsStiff)
                scaleMin?.invoke(target, p.scaleMinimum)
            }
        }
    }

    private fun logSampled(module: XposedModule, tag: String, preset: Int, isOpen: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (now - lastAppliedLogMs >= 3000L) {
            lastAppliedLogMs = now
            module.log(
                Log.INFO,
                OriginLiveConfig.TAG,
                "[LauncherAnimPreset] Applied native $tag preset=$preset isOpen=$isOpen",
            )
        }
    }

    fun hook(module: XposedModule, classLoader: ClassLoader) {
        if (!installed.compareAndSet(false, true)) return
        var sfNativeHooks = 0
        var dragLayerHooks = 0
        var providerHooks = 0
        var motionBlurHooks = 0
        var genericSpringHooks = 0
        var thermalHooks = 0

        val sfHandles = SfSpringHandles(classLoader)

        // =========================================================================
        // 1. LAYER 1A — Native SurfaceFlinger WindowTransition.writeToParcel
        //    Mutates exact Lp/j; + Lp/p; + dyBlur + motionBlur right before Binder IPC
        //    to vivo_nrt_service C++. Covers ALL WindowTransition subclasses at 144Hz.
        // =========================================================================
        sfHandles.clsWinTrans?.let { clsWT ->
            runCatching {
                val mWrite = clsWT.getDeclaredMethod(
                    "writeToParcel",
                    Parcel::class.java,
                    Int::class.javaPrimitiveType,
                ).apply { isAccessible = true }
                module.hook(mWrite).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val preset = OriginConfigHolder.current().launcherAnimPreset
                    if (preset != 0) {
                        val wt = chain.thisObject
                        if (wt != null) {
                            val isOpen = runCatching { sfHandles.trIsOpen?.getBoolean(wt) == true }.getOrDefault(false)
                            profileFor(preset, isOpen)?.let { profile ->
                                if (sfHandles.applyToWindowTransition(wt, profile)) {
                                    logSampled(module, "WindowTransition", preset, isOpen)
                                }
                            }
                        }
                    }
                    chain.proceed()
                }
                sfNativeHooks++
            }
        }

        // =========================================================================
        // 2. LAYER 1B — Native Mid-Flight Spam Reverse (Lp/l;.<init>(Lapptransition/c;))
        //    Ensures rapid parallel app-spam reversals use exact preset physics in SF C++.
        // =========================================================================
        if (sfHandles.clsPL != null && sfHandles.clsC != null) {
            runCatching {
                val ctor = sfHandles.clsPL.getDeclaredConstructor(sfHandles.clsC).apply { isAccessible = true }
                module.hook(ctor).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val res = chain.proceed()
                    val preset = OriginConfigHolder.current().launcherAnimPreset
                    if (preset != 0) {
                        val pl = chain.thisObject
                        val cArg = chain.getArg(0)
                        if (pl != null && cArg != null) {
                            val isOpen = runCatching { sfHandles.cIsOpen?.getBoolean(cArg) == true }.getOrDefault(false)
                            profileFor(preset, isOpen)?.let { profile ->
                                if (sfHandles.applyToReverseParams(pl, profile)) {
                                    logSampled(module, "SpamReverse(p.l)", preset, isOpen)
                                }
                            }
                        }
                    }
                    res
                }
                sfNativeHooks++
            }
        }

        // =========================================================================
        // 3. LAYER 1C & 1D — Native DragLayer (Lo/i; -> Ld/p;.b) + Ln/a; Factories
        // =========================================================================
        runCatching {
            val clsNA = Class.forName("n.a", false, classLoader)
            val clsOI = runCatching { Class.forName("o.i", false, classLoader) }.getOrNull()
            val clsHA = runCatching { Class.forName("h.a", false, classLoader) }.getOrNull()
            val setters = ProviderSetters(clsNA)
            val dragHandles = clsOI?.let { DragLayerFieldHandles(it) }

            fun applyAllToProvider(target: Any, preset: Int, isOpen: Boolean) {
                val profile = profileFor(preset, isOpen) ?: return
                if (clsNA.isInstance(target)) {
                    setters.apply(target, profile, isOpen)
                }
                if (clsOI != null && dragHandles != null && clsOI.isInstance(target)) {
                    dragHandles.apply(target, profile)
                }
            }

            // App Close factories on Ln/a;: c(Context,Z,Z,Z,h.a), y(Context,h.a), a(Context), A(I)
            if (clsHA != null) {
                runCatching {
                    val mClose = clsNA.getDeclaredMethod(
                        "c",
                        Context::class.java,
                        Boolean::class.javaPrimitiveType,
                        Boolean::class.javaPrimitiveType,
                        Boolean::class.javaPrimitiveType,
                        clsHA,
                    ).apply { isAccessible = true }
                    module.hook(mClose).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val res = chain.proceed()
                        val preset = OriginConfigHolder.current().launcherAnimPreset
                        if (preset != 0 && res != null) applyAllToProvider(res, preset, isOpen = false)
                        res
                    }
                    providerHooks++
                }
                runCatching {
                    val mQuickClose = clsNA.getDeclaredMethod("y", Context::class.java, clsHA)
                        .apply { isAccessible = true }
                    module.hook(mQuickClose).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val res = chain.proceed()
                        val preset = OriginConfigHolder.current().launcherAnimPreset
                        if (preset != 0 && res != null) applyAllToProvider(res, preset, isOpen = false)
                        res
                    }
                    providerHooks++
                }
            }

            runCatching {
                val mScaleHome = clsNA.getDeclaredMethod("a", Context::class.java).apply { isAccessible = true }
                module.hook(mScaleHome).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val res = chain.proceed()
                    val preset = OriginConfigHolder.current().launcherAnimPreset
                    if (preset != 0 && res != null) applyAllToProvider(res, preset, isOpen = false)
                    res
                }
                providerHooks++
            }

            // Missed in v1: Ln/a;.A(I)Ln/a; used directly by Ls/c;.a & Ls/h;.a on Close!
            runCatching {
                val mCloseInt = clsNA.getDeclaredMethod("A", Int::class.javaPrimitiveType).apply { isAccessible = true }
                module.hook(mCloseInt).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val res = chain.proceed()
                    val preset = OriginConfigHolder.current().launcherAnimPreset
                    if (preset != 0 && res != null) applyAllToProvider(res, preset, isOpen = false)
                    res
                }
                providerHooks++
            }

            // App Open & DragLayer factories on Lo/i;: K3(), L3(I), N3(I), O3(Z), A(I), B(I, h.a)
            if (clsOI != null && dragHandles != null) {
                runCatching {
                    val mK3 = clsOI.getDeclaredMethod("K3").apply { isAccessible = true }
                    module.hook(mK3).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val res = chain.proceed()
                        val preset = OriginConfigHolder.current().launcherAnimPreset
                        if (preset != 0 && res != null) applyAllToProvider(res, preset, isOpen = true)
                        res
                    }
                    dragLayerHooks++
                }
                runCatching {
                    val mO3 = clsOI.getDeclaredMethod("O3", Boolean::class.javaPrimitiveType).apply { isAccessible = true }
                    module.hook(mO3).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val res = chain.proceed()
                        val preset = OriginConfigHolder.current().launcherAnimPreset
                        val target = chain.thisObject
                        if (preset != 0 && target != null) {
                            val isOpen = chain.getArg(0) as? Boolean ?: true
                            applyAllToProvider(target, preset, isOpen = isOpen)
                        }
                        res
                    }
                    dragLayerHooks++
                }
                for (name in listOf("L3", "N3", "A")) {
                    runCatching {
                        val m = clsOI.getDeclaredMethod(name, Int::class.javaPrimitiveType).apply { isAccessible = true }
                        module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                            val res = chain.proceed()
                            val preset = OriginConfigHolder.current().launcherAnimPreset
                            if (preset != 0 && res != null) applyAllToProvider(res, preset, isOpen = true)
                            res
                        }
                        dragLayerHooks++
                    }
                }
                if (clsHA != null) {
                    runCatching {
                        val mB = clsOI.getDeclaredMethod("B", Int::class.javaPrimitiveType, clsHA)
                            .apply { isAccessible = true }
                        module.hook(mB).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                            val res = chain.proceed()
                            val preset = OriginConfigHolder.current().launcherAnimPreset
                            if (preset != 0 && res != null) applyAllToProvider(res, preset, isOpen = true)
                            res
                        }
                        providerHooks++
                    }
                }
            }
        }

        // =========================================================================
        // 4. LAYER 2 — Real Hardware Motion Blur Switch (Lapptransition/b3;)
        //    HyperOS 4 -> ON | ColorOS 17 & iOS -> crisp OFF | Stock -> Stock
        // =========================================================================
        runCatching {
            val clsB3 = Class.forName("apptransition.b3", false, classLoader)
            val fSoft = runCatching { clsB3.getDeclaredField("f").apply { isAccessible = true } }.getOrNull()
            val fState = runCatching { clsB3.getDeclaredField("g").apply { isAccessible = true } }.getOrNull()

            runCatching {
                val mIsEnabled = clsB3.getDeclaredMethod("f").apply { isAccessible = true }
                module.hook(mIsEnabled).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    when (OriginConfigHolder.current().launcherAnimPreset) {
                        1, 2 -> false
                        3 -> true
                        else -> chain.proceed()
                    }
                }
                motionBlurHooks++
            }

            runCatching {
                val mSetMotionBlur = clsB3.declaredMethods.firstOrNull {
                    it.name == "g" && it.parameterTypes.size == 3 &&
                        it.parameterTypes[2] == Boolean::class.javaPrimitiveType
                }?.apply { isAccessible = true }
                if (mSetMotionBlur != null) {
                    module.hook(mSetMotionBlur).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        when (OriginConfigHolder.current().launcherAnimPreset) {
                            1, 2 -> return@intercept null
                            3 -> {
                                runCatching {
                                    fSoft?.setBoolean(null, true)
                                    fState?.setBoolean(null, true)
                                }
                                chain.proceed()
                            }
                            else -> chain.proceed()
                        }
                    }
                    motionBlurHooks++
                }
            }
        }

        // =========================================================================
        // 5. LAYER 3 — Fallback Launcher UI Springs (folders, workspace, Quickstep)
        // =========================================================================
        val floatSpringClasses = listOf(
            "com.android.launcher3.anim.SpringAnimationBuilder",
            "com.android.quickstep.utils.SpringAnimationHelper",
            "androidx.dynamicanimation.animation.SpringForce",
        )
        for (clsName in floatSpringClasses) {
            runCatching {
                val cls = Class.forName(clsName, false, classLoader)
                runCatching {
                    val mStiff = cls.getDeclaredMethod("setStiffness", Float::class.javaPrimitiveType)
                        .apply { isAccessible = true }
                    module.hook(mStiff).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val t = genericTuningFor(OriginConfigHolder.current().launcherAnimPreset)
                        if (t != null) {
                            val orig = (chain.getArg(0) as? Float) ?: return@intercept chain.proceed()
                            if (orig > 10f && orig < 5000f) {
                                val next = (orig * t.stiffnessScale).coerceIn(t.minStiffness, t.maxStiffness)
                                return@intercept chain.proceed(arrayOf<Any?>(next))
                            }
                        }
                        chain.proceed()
                    }
                    genericSpringHooks++
                }
                runCatching {
                    val mDamp = cls.getDeclaredMethod("setDampingRatio", Float::class.javaPrimitiveType)
                        .apply { isAccessible = true }
                    module.hook(mDamp).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val t = genericTuningFor(OriginConfigHolder.current().launcherAnimPreset)
                        if (t != null) {
                            val orig = (chain.getArg(0) as? Float) ?: return@intercept chain.proceed()
                            if (orig in 0.25f..1.4f) {
                                return@intercept chain.proceed(arrayOf<Any?>(t.dampingRatio))
                            }
                        }
                        chain.proceed()
                    }
                    genericSpringHooks++
                }
            }
        }

        runCatching {
            val cls = Class.forName("com.android.quickstep.utils.SpringAnimationHelper\$SpringForce", false, classLoader)
            runCatching {
                val mStiff = cls.getDeclaredMethod("setStiffness", Float::class.javaPrimitiveType)
                    .apply { isAccessible = true }
                module.hook(mStiff).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val t = genericTuningFor(OriginConfigHolder.current().launcherAnimPreset)
                    if (t != null) {
                        val orig = (chain.getArg(0) as? Float) ?: return@intercept chain.proceed()
                        if (orig > 10f && orig < 5000f) {
                            val next = (orig * t.stiffnessScale).coerceIn(t.minStiffness, t.maxStiffness)
                            return@intercept chain.proceed(arrayOf<Any?>(next))
                        }
                    }
                    chain.proceed()
                }
                genericSpringHooks++
            }
            runCatching {
                val mDamp = cls.getDeclaredMethod("setDampingRatio", Double::class.javaPrimitiveType)
                    .apply { isAccessible = true }
                module.hook(mDamp).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val t = genericTuningFor(OriginConfigHolder.current().launcherAnimPreset)
                    if (t != null) {
                        val orig = (chain.getArg(0) as? Double) ?: return@intercept chain.proceed()
                        if (orig in 0.25..1.4) {
                            return@intercept chain.proceed(arrayOf<Any?>(t.dampingRatio.toDouble()))
                        }
                    }
                    chain.proceed()
                }
                genericSpringHooks++
            }
        }

        // =========================================================================
        // 6. LAYER 4 — True PD2453 Anti-Thermal & Flagship Perf Unlock
        //    (Pairs with system_server + com.pemPieProcess ThermalAnimUnlockHook)
        // =========================================================================
        runCatching {
            val cls = Class.forName("com.android.quickstep.VivoUpdateMonitor", false, classLoader)
            runCatching {
                val m = cls.getDeclaredMethod("isHeightTempProtect").apply { isAccessible = true }
                module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (OriginConfigHolder.current().launcherAntiThermalThrottle) return@intercept false
                    chain.proceed()
                }
                thermalHooks++
            }
        }

        runCatching {
            val cls = Class.forName("com.android.quickstep.perf.QuickstepFeatureManager", false, classLoader)

            val forceFalseMethods = listOf(
                "isAnimGrade2",
                "isDisableLauncherScale",
                "isDisableRoundRadius",
                "isIsForbidRecentSpring",
                "getForbidConfigMultiRender",
            )
            for (name in forceFalseMethods) {
                runCatching {
                    val m = cls.getDeclaredMethod(name).apply { isAccessible = true }
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        if (OriginConfigHolder.current().launcherAntiThermalThrottle) return@intercept false
                        chain.proceed()
                    }
                    thermalHooks++
                }
            }

            val forceTrueMethods = listOf(
                "isAnim2Support",
                "isWindowAnimAsyncEnabled",
                "isWindowAnimFirstEnabled",
                "isVBoostRt",
                "isGraphicsBufferPoolEnabled",
                "isWindowG2Corner",
            )
            for (name in forceTrueMethods) {
                runCatching {
                    val m = cls.getDeclaredMethod(name).apply { isAccessible = true }
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        if (OriginConfigHolder.current().launcherAntiThermalThrottle) return@intercept true
                        chain.proceed()
                    }
                    thermalHooks++
                }
            }

            val forceZeroMethods = listOf(
                "getDeferFrameCount",
                "getAllFps",
                "getRecentsFps",
                "getCameraFps",
                "getSysUIPanelFps",
                "getSysUIPanelFpsForBlur",
                "getAtomicTaskFps",
                "getEnterRecentsFpsForTaskBar",
            )
            for (name in forceZeroMethods) {
                runCatching {
                    val m = cls.getDeclaredMethod(name).apply { isAccessible = true }
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        if (OriginConfigHolder.current().launcherAntiThermalThrottle) return@intercept 0
                        chain.proceed()
                    }
                    thermalHooks++
                }
            }
        }

        runCatching {
            val clsFps = Class.forName("com.android.quickstep.perf.QuickstepFpsManager", false, classLoader)
            runCatching {
                val mSpecial = clsFps.getDeclaredMethod("getAllFpsForSpecialPlatform").apply { isAccessible = true }
                module.hook(mSpecial).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (OriginConfigHolder.current().launcherAntiThermalThrottle) return@intercept 0
                    chain.proceed()
                }
                thermalHooks++
            }
            runCatching {
                val mSetFps = clsFps.getDeclaredMethod(
                    "setFps",
                    Int::class.javaPrimitiveType,
                    Boolean::class.javaPrimitiveType,
                    Boolean::class.javaPrimitiveType,
                ).apply { isAccessible = true }
                module.hook(mSetFps).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (OriginConfigHolder.current().launcherAntiThermalThrottle) {
                        val reqFps = chain.getArg(0) as? Int ?: 0
                        if (reqFps in 1..119) return@intercept false
                    }
                    chain.proceed()
                }
                thermalHooks++
            }
        }

        module.log(
            Log.INFO,
            OriginLiveConfig.TAG,
            "[LauncherAnimPreset] Installed $sfNativeHooks sfNative + $dragLayerHooks dragLayer + " +
                "$providerHooks provider + $motionBlurHooks motionBlur + " +
                "$genericSpringHooks genericSpring + $thermalHooks thermal/flagship hooks in com.bbk.launcher2",
        )
    }
}
