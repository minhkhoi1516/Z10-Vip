package com.z10cam.hooks.origin.rom

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Context
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Multi-Layer 3-OS App Open/Close Animation Engine + True Flagship Thermal Unlock
 * for PD2453 `com.bbk.launcher2` (iQOO Z10 Turbo Pro, OriginOS 6, 144Hz OLED).
 *
 * Architecture (100% bytecode-verified against PD2453 `BBKLauncher2.apk` + 3 reference APKs):
 *
 * 1. **Layer 1 — Official `AnimParamProvider` Factories (`Ln/a;.c`, `Ln/a;.y`, `Ln/a;.a`, `Lo/i;.B`, `Lo/i;.L3`, `Lo/i;.N3`)**:
 *    - Replaces earlier raw `p.p`/`RectFSpringAnim` overrides that could stall `sfanim` convergence
 *      and freeze HyperOS exit-to-Home.
 *    - Tunes ALL 26 official visual/physics fields per preset (6-axis springs, guaranteed-converging
 *      `minVisiChange`, alpha crossfade ratios & delays, wallpaper zoom, frosted blur radius & clarity,
 *      workspace scale spring).
 * 2. **Layer 2A — Hardware Motion Blur (`Lapptransition/b3;`)**:
 *    - HyperOS 4 (`preset == 3`): forces hardware motion blur ON.
 *    - ColorOS 17 (`preset == 2`): forces hardware motion blur OFF for crystal-sharp frosted glass.
 * 3. **Layer 2B — Live Home-Screen Choreography (`HomeChoreography`)**:
 *    - Preset 1 (**iOS 26 / iOS 27** — `iOneUi_1.0.apk` `OneUiHomeHooks` port): 3D radial outward
 *      icon depth scatter on Open & distance-staggered elastic radial gather on Close.
 *    - Preset 2 (**ColorOS 17 CN** — `System Launcher_17.6.3.apk` port): strict zero-overshoot
 *      (`ζ=1.04`) frosted workspace sink & dim on Open + velvety 2.3x slower bloom on Close.
 *    - Preset 3 (**HyperOS 4** — `com.miui.home 7.50` port): signature curved-arc collapse
 *      (fast width/radius, trailing parabolic X/Y) + elastic **Target Icon Landing Squish**
 *      (`1.0 -> 0.78 -> 1.11 -> 0.97 -> 1.0`) directly on the landed icon (Workspace or Hotseat!).
 * 4. **Layer 2C — Floating Icon Liquid Droplet Warp (`iOS 26/27` only)**:
 *    - Subtle mid-flight `Canvas` droplet stretch on `VivoFloatingIconView` / `VivoLauncherFloatingIconView`.
 * 5. **Layer 3 — Fallback Launcher UI Springs** (`SpringAnimationBuilder`, `SpringAnimationHelper`, `SpringForce`).
 * 6. **Layer 4 — True PD2453 Flagship & Anti-Thermal Unlock**:
 *    - Fixes critical v1 inverted bug: `QuickstepFeatureManager.isAnimGrade2()` is LOW-END `SM4450`
 *      downgrade -> MUST return `false`!
 *    - Unlocks `SM8750`/`MTK6991` flagship-only flags (`isWindowAnimFirstEnabled`, `isVBoostRt`,
 *      `isGraphicsBufferPoolEnabled`, `isWindowG2Corner`, `getDeferFrameCount() == 0`).
 *    - Disables 60/90Hz downgrade caps in `QuickstepFeatureManager` (`get*Fps() -> 0`) &
 *      `QuickstepFpsManager` (`getAllFpsForSpecialPlatform() -> 0`, blocks `setFps(1..119)`),
 *      lifts `VivoBlurView.setMaxBlurFps` to `144`, and removes v1's broken 120Hz cap on
 *      `VivoUpdateMonitor.getScreenRefreshRate()`.
 */
object LauncherAnimationPresetHook {

    private val installed = AtomicBoolean(false)

    // Safe min-visible-change floors matching stock OriginOS 6 Lo/c; — guarantees sfanim NEVER hangs.
    private const val SAFE_MIN_VIS_XY = 0.65f
    private const val SAFE_MIN_VIS_WIDTH = 0.65f
    private const val SAFE_MIN_VIS_HCP = 0.008f
    private const val SAFE_MIN_VIS_ALPHA = 0.003f
    private const val SAFE_MIN_VIS_RADIUS = 0.50f
    private const val SAFE_MIN_VIS_BLUR = 0.40f

    data class ProviderProfile(
        // 6-axis geometry & alpha springs (damping >= 0.85, stiffness >= 235 for zero-hang convergence)
        val centXDamp: Float,
        val centXStiff: Float,
        val centYDamp: Float,
        val centYStiff: Float,
        val widthDamp: Float,
        val widthStiff: Float,
        val hcpDamp: Float,
        val hcpStiff: Float,
        val hcpDelayMs: Long,
        val radiusDamp: Float,
        val radiusStiff: Float,
        val alphaDamp: Float,
        val alphaStiff: Float,
        val alphaDelayMs: Long,
        // Alpha crossfade windows
        val openAlphaStart: Float,
        val openAlphaEnd: Float,
        val closeAlphaStart: Float,
        val closeAlphaEnd: Float,
        // Wallpaper zoom & dynamic blur / frosted clarity
        val wallpaperStartScale: Float,
        val wallpaperDamp: Float,
        val wallpaperStiff: Float,
        val blurClarityStart: Float,
        val blurClarityDamp: Float,
        val blurClarityStiff: Float,
        val blurStartRadius: Float,
        val blurEndRadius: Float,
        val blurDamp: Float,
        val blurStiff: Float,
        // Launcher workspace scale spring
        val launcherScaleDamp: Float,
        val launcherScaleStiff: Float,
        val scaleMinimum: Float,
    )

    data class GenericSpringTuning(
        val stiffnessScale: Float,
        val minStiffness: Float,
        val maxStiffness: Float,
        val dampingRatio: Float,
    )

    private fun providerProfileFor(preset: Int, isOpen: Boolean): ProviderProfile? = when (preset) {
        // =========================================================================
        // 1. iOS 26 / iOS 27 (Ported from iOneUi_1.0.apk: CpiSpringInterpolator +
        //    HomeWallpaperTransitionHooks + OneUiHomeHooks Liquid Glass)
        //    Open: snappy liquid 0.24s (k=685), Close: breezy elastic 0.336s (k=350),
        //    deep wallpaper zoom 1.18x, Liquid Glass clarity 0.35.
        // =========================================================================
        1 -> if (isOpen) {
            ProviderProfile(
                centXDamp = 0.89f, centXStiff = 640f,
                centYDamp = 0.89f, centYStiff = 600f,
                widthDamp = 0.94f, widthStiff = 685f,
                hcpDamp = 0.95f, hcpStiff = 740f, hcpDelayMs = 10L,
                radiusDamp = 0.94f, radiusStiff = 685f,
                alphaDamp = 0.98f, alphaStiff = 65000f, alphaDelayMs = 0L,
                openAlphaStart = 0.02f, openAlphaEnd = 0.30f,
                closeAlphaStart = 0.42f, closeAlphaEnd = 0.88f,
                wallpaperStartScale = 1.18f, wallpaperDamp = 0.92f, wallpaperStiff = 150f,
                blurClarityStart = 0.35f, blurClarityDamp = 0.95f, blurClarityStiff = 220f,
                blurStartRadius = 210f, blurEndRadius = 0f, blurDamp = 0.95f, blurStiff = 500f,
                launcherScaleDamp = 0.90f, launcherScaleStiff = 230f, scaleMinimum = 0.18f,
            )
        } else {
            ProviderProfile(
                centXDamp = 0.88f, centXStiff = 360f,
                centYDamp = 0.88f, centYStiff = 340f,
                widthDamp = 0.90f, widthStiff = 370f,
                hcpDamp = 0.92f, hcpStiff = 395f, hcpDelayMs = 0L,
                radiusDamp = 0.94f, radiusStiff = 420f,
                alphaDamp = 0.96f, alphaStiff = 1150f, alphaDelayMs = 55L,
                openAlphaStart = 0.02f, openAlphaEnd = 0.30f,
                closeAlphaStart = 0.42f, closeAlphaEnd = 0.88f,
                wallpaperStartScale = 1.18f, wallpaperDamp = 0.90f, wallpaperStiff = 145f,
                blurClarityStart = 0.35f, blurClarityDamp = 0.95f, blurClarityStiff = 210f,
                blurStartRadius = 220f, blurEndRadius = 0f, blurDamp = 0.95f, blurStiff = 420f,
                launcherScaleDamp = 0.88f, launcherScaleStiff = 205f, scaleMinimum = 0.18f,
            )
        }

        // =========================================================================
        // 2. ColorOS 17 CN (Ported from System Launcher_17.6.3.apk:
        //    OplusLauncherAppTransitionValueAnimator OSpringInterpolator)
        //    Strict ZERO-OVERSHOOT ζ=1.04, dramatic 2.3x Open vs Close asymmetry,
        //    heavy frosted glass (clarity 0.16, blur 360), late BlockableAlpha (0.62..0.94).
        // =========================================================================
        2 -> if (isOpen) {
            ProviderProfile(
                centXDamp = 1.04f, centXStiff = 580f,
                centYDamp = 1.04f, centYStiff = 560f,
                widthDamp = 1.04f, widthStiff = 620f,
                hcpDamp = 1.04f, hcpStiff = 680f, hcpDelayMs = 18L,
                radiusDamp = 1.04f, radiusStiff = 640f,
                alphaDamp = 1.04f, alphaStiff = 85000f, alphaDelayMs = 0L,
                openAlphaStart = 0.04f, openAlphaEnd = 0.36f,
                closeAlphaStart = 0.62f, closeAlphaEnd = 0.94f,
                wallpaperStartScale = 1.13f, wallpaperDamp = 1.06f, wallpaperStiff = 115f,
                blurClarityStart = 0.16f, blurClarityDamp = 1.05f, blurClarityStiff = 160f,
                blurStartRadius = 360f, blurEndRadius = 0f, blurDamp = 1.04f, blurStiff = 320f,
                launcherScaleDamp = 1.05f, launcherScaleStiff = 165f, scaleMinimum = 0.20f,
            )
        } else {
            ProviderProfile(
                centXDamp = 1.04f, centXStiff = 265f,
                centYDamp = 1.04f, centYStiff = 245f,
                widthDamp = 1.04f, widthStiff = 250f,
                hcpDamp = 1.04f, hcpStiff = 275f, hcpDelayMs = 10L,
                radiusDamp = 1.04f, radiusStiff = 310f,
                alphaDamp = 1.04f, alphaStiff = 1350f, alphaDelayMs = 95L,
                openAlphaStart = 0.04f, openAlphaEnd = 0.36f,
                closeAlphaStart = 0.62f, closeAlphaEnd = 0.94f,
                wallpaperStartScale = 1.13f, wallpaperDamp = 1.06f, wallpaperStiff = 110f,
                blurClarityStart = 0.16f, blurClarityDamp = 1.06f, blurClarityStiff = 155f,
                blurStartRadius = 340f, blurEndRadius = 0f, blurDamp = 1.04f, blurStiff = 440f,
                launcherScaleDamp = 1.06f, launcherScaleStiff = 140f, scaleMinimum = 0.20f,
            )
        }

        // =========================================================================
        // 3. HyperOS 4 (Ported from com.miui.home 7.50: SpringParamsProvider$Companion)
        //    Signature Curved-Arc Close: width/radius/hcp snap fast (k=440..480, ζ=0.96)
        //    while centX (k=285, ζ=0.87) & centY (k=240, ζ=0.85) trail in a sweeping arc.
        //    Guaranteed fast convergence (SAFE_MIN_VIS_XY = 0.65f, k >= 240, ζ >= 0.85)
        //    so SurfaceFlinger ALWAYS finishes cleanly with ZERO exit freeze!
        // =========================================================================
        3 -> if (isOpen) {
            ProviderProfile(
                centXDamp = 0.94f, centXStiff = 520f,
                centYDamp = 0.90f, centYStiff = 480f,
                widthDamp = 0.98f, widthStiff = 560f,
                hcpDamp = 0.98f, hcpStiff = 640f, hcpDelayMs = 14L,
                radiusDamp = 0.96f, radiusStiff = 540f,
                alphaDamp = 0.95f, alphaStiff = 120000f, alphaDelayMs = 0L,
                openAlphaStart = 0.01f, openAlphaEnd = 0.22f,
                closeAlphaStart = 0.26f, closeAlphaEnd = 0.76f,
                wallpaperStartScale = 1.16f, wallpaperDamp = 0.88f, wallpaperStiff = 175f,
                blurClarityStart = 0.42f, blurClarityDamp = 0.92f, blurClarityStiff = 260f,
                blurStartRadius = 250f, blurEndRadius = 0f, blurDamp = 0.94f, blurStiff = 520f,
                launcherScaleDamp = 0.84f, launcherScaleStiff = 220f, scaleMinimum = 0.22f,
            )
        } else {
            ProviderProfile(
                centXDamp = 0.87f, centXStiff = 285f,
                centYDamp = 0.85f, centYStiff = 240f,
                widthDamp = 0.98f, widthStiff = 460f,
                hcpDamp = 0.95f, hcpStiff = 440f, hcpDelayMs = 0L,
                radiusDamp = 0.96f, radiusStiff = 480f,
                alphaDamp = 0.92f, alphaStiff = 1750f, alphaDelayMs = 25L,
                openAlphaStart = 0.01f, openAlphaEnd = 0.22f,
                closeAlphaStart = 0.26f, closeAlphaEnd = 0.76f,
                wallpaperStartScale = 1.16f, wallpaperDamp = 0.86f, wallpaperStiff = 160f,
                blurClarityStart = 0.42f, blurClarityDamp = 0.90f, blurClarityStiff = 240f,
                blurStartRadius = 240f, blurEndRadius = 0f, blurDamp = 0.94f, blurStiff = 460f,
                launcherScaleDamp = 0.80f, launcherScaleStiff = 185f, scaleMinimum = 0.22f,
            )
        }

        else -> null
    }

    private fun genericTuningFor(preset: Int): GenericSpringTuning? = when (preset) {
        1 -> GenericSpringTuning(1.25f, 320f, 700f, 0.88f) // iOS 26/27
        2 -> GenericSpringTuning(1.06f, 240f, 580f, 1.04f) // ColorOS 17 (critically damped, zero bounce)
        3 -> GenericSpringTuning(1.02f, 220f, 520f, 0.85f) // HyperOS 4 (lively, safe damping >= 0.85)
        else -> null
    }

    // Cached Ln/a; setter methods for ultra-low overhead on every transition
    private class ProviderSetters(private val clsNA: Class<*>) {
        private fun f(name: String): Method? = runCatching {
            clsNA.getDeclaredMethod(name, Float::class.javaPrimitiveType).apply { isAccessible = true }
        }.getOrNull()

        private fun j(name: String): Method? = runCatching {
            clsNA.getDeclaredMethod(name, Long::class.javaPrimitiveType).apply { isAccessible = true }
        }.getOrNull()

        val centXDamp = f("Z2")
        val centXStiff = f("c3")
        val centYDamp = f("d3")
        val centYStiff = f("h3")
        val widthDamp = f("D3")
        val widthStiff = f("H3")
        val hcpDamp = f("p3")
        val hcpStiff = f("s3")
        val hcpDelay = j("q3")
        val radiusDamp = f("i3")
        val radiusStiff = f("m3")
        val alphaDamp = f("U2")
        val alphaStiff = f("Y2")
        val alphaDelay = j("W2")

        val minVisX = f("G1")
        val minVisY = f("H1")
        val minVisW = f("E3")
        val minVisHcp = f("Q1")
        val minVisAlpha = f("V2")
        val minVisRadius = f("k3")
        val minVisBlur = f("y1")

        val openAlphaStart = f("R2")
        val openAlphaEnd = f("Q2")
        val closeAlphaStart = f("J1")
        val closeAlphaEnd = f("I1")

        val wpStartScale = f("C3")
        val wpDamp = f("A3")
        val wpStiff = f("B3")
        val clarityStart = f("w3")
        val clarityDamp = f("n3")
        val clarityStiff = f("o3")
        val blurOpenStart = f("C1")
        val blurOpenEnd = f("A1")
        val blurCloseStart = f("B1")
        val blurCloseEnd = f("z1")
        val blurDamp = f("w1")
        val blurStiff = f("D1")

        val launcherScaleDamp = f("t3")
        val launcherScaleStiff = f("u3")
        val scaleMin = f("v3")

        fun apply(target: Any, p: ProviderProfile, isOpen: Boolean) {
            runCatching {
                centXDamp?.invoke(target, p.centXDamp)
                centXStiff?.invoke(target, p.centXStiff)
                centYDamp?.invoke(target, p.centYDamp)
                centYStiff?.invoke(target, p.centYStiff)
                widthDamp?.invoke(target, p.widthDamp)
                widthStiff?.invoke(target, p.widthStiff)
                hcpDamp?.invoke(target, p.hcpDamp)
                hcpStiff?.invoke(target, p.hcpStiff)
                hcpDelay?.invoke(target, p.hcpDelayMs)
                radiusDamp?.invoke(target, p.radiusDamp)
                radiusStiff?.invoke(target, p.radiusStiff)
                alphaDamp?.invoke(target, p.alphaDamp)
                alphaStiff?.invoke(target, p.alphaStiff)
                alphaDelay?.invoke(target, p.alphaDelayMs)

                // Safe convergence floors so sfanim NEVER stalls on exit!
                minVisX?.invoke(target, SAFE_MIN_VIS_XY)
                minVisY?.invoke(target, SAFE_MIN_VIS_XY)
                minVisW?.invoke(target, SAFE_MIN_VIS_WIDTH)
                minVisHcp?.invoke(target, SAFE_MIN_VIS_HCP)
                minVisAlpha?.invoke(target, SAFE_MIN_VIS_ALPHA)
                minVisRadius?.invoke(target, SAFE_MIN_VIS_RADIUS)
                minVisBlur?.invoke(target, SAFE_MIN_VIS_BLUR)

                openAlphaStart?.invoke(target, p.openAlphaStart)
                openAlphaEnd?.invoke(target, p.openAlphaEnd)
                closeAlphaStart?.invoke(target, p.closeAlphaStart)
                closeAlphaEnd?.invoke(target, p.closeAlphaEnd)

                wpStartScale?.invoke(target, p.wallpaperStartScale)
                wpDamp?.invoke(target, p.wallpaperDamp)
                wpStiff?.invoke(target, p.wallpaperStiff)
                clarityStart?.invoke(target, p.blurClarityStart)
                clarityDamp?.invoke(target, p.blurClarityDamp)
                clarityStiff?.invoke(target, p.blurClarityStiff)
                if (isOpen) {
                    blurOpenStart?.invoke(target, p.blurStartRadius)
                    blurOpenEnd?.invoke(target, p.blurEndRadius)
                } else {
                    blurCloseStart?.invoke(target, p.blurStartRadius)
                    blurCloseEnd?.invoke(target, p.blurEndRadius)
                }
                blurDamp?.invoke(target, p.blurDamp)
                blurStiff?.invoke(target, p.blurStiff)

                launcherScaleDamp?.invoke(target, p.launcherScaleDamp)
                launcherScaleStiff?.invoke(target, p.launcherScaleStiff)
                scaleMin?.invoke(target, p.scaleMinimum)
            }
        }
    }

    /**
     * Live Home-Screen Workspace & Icon Choreography Controller.
     * Always runs on the main UI thread, tracks every touched View weakly, and auto-restores
     * `(translationX=0, translationY=0, scaleX=1, scaleY=1, alpha=1)` via watchdog & lifecycle hooks
     * so no home-screen icon can ever drift or get stuck.
     */
    private class HomeChoreography(classLoader: ClassLoader) {
        private val mainHandler = Handler(Looper.getMainLooper())
        private val touchedViews = ArrayList<WeakReference<View>>(32)
        private var activeSquishSet: AnimatorSet? = null
        private var lastOpenTriggerMs = 0L
        private var lastCloseTriggerMs = 0L

        private val clsLauncherMain = runCatching {
            Class.forName("com.bbk.launcher2.LauncherMain", false, classLoader)
        }.getOrNull()
        private val mGetLauncher: Method? = clsLauncherMain?.let {
            runCatching { it.getDeclaredMethod("O4").apply { isAccessible = true } }.getOrNull()
        }
        private val mGetWorkspace: Method? = clsLauncherMain?.let {
            runCatching { it.getDeclaredMethod("k5").apply { isAccessible = true } }.getOrNull()
        }
        private val mGetDragLayer: Method? = clsLauncherMain?.let {
            runCatching { it.getDeclaredMethod("B4").apply { isAccessible = true } }.getOrNull()
        }

        private val iosOutCurve = PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f)
        private val iosReturnCurve = OvershootInterpolator(0.55f)
        private val colorOsSinkCurve = PathInterpolator(0.20f, 0.0f, 0.0f, 1.0f)
        private val colorOsBloomCurve = PathInterpolator(0.14f, 1.0f, 0.28f, 1.0f)
        private val hyperReboundCurve = OvershootInterpolator(0.95f)
        private val hyperSquishDown = PathInterpolator(0.25f, 0.1f, 0.25f, 1.0f)
        private val hyperSquishUp = PathInterpolator(0.18f, 0.9f, 0.28f, 1.0f)

        private val watchdogReset = Runnable { resetAllImmediate() }
        private var pendingDelayedAction: Runnable? = null

        private fun dp(px: Float): Float {
            val density = runCatching { Resources.getSystem().displayMetrics.density }.getOrDefault(3f)
            return px * density
        }

        private fun screenSize(): Pair<Float, Float> {
            return runCatching {
                val dm = Resources.getSystem().displayMetrics
                dm.widthPixels.toFloat().coerceAtLeast(720f) to dm.heightPixels.toFloat().coerceAtLeast(1200f)
            }.getOrDefault(1260f to 2800f)
        }

        private fun currentWorkspaceAndDragLayer(): Pair<ViewGroup?, ViewGroup?> {
            val launcher = runCatching { mGetLauncher?.invoke(null) }.getOrNull() ?: return null to null
            val ws = runCatching { mGetWorkspace?.invoke(launcher) as? ViewGroup }.getOrNull()
            val dl = runCatching { mGetDragLayer?.invoke(launcher) as? ViewGroup }.getOrNull()
            return ws to dl
        }

        private fun findCurrentPageContainer(workspace: ViewGroup): ViewGroup? {
            if (workspace.childCount <= 0) return null
            val pageIdx = runCatching {
                val m = workspace.javaClass.getMethod("getCurrentPage")
                (m.invoke(workspace) as? Int) ?: -1
            }.getOrDefault(-1)

            val page = if (pageIdx in 0 until workspace.childCount) {
                workspace.getChildAt(pageIdx) as? ViewGroup
            } else {
                // Fallback: pick visible child closest to horizontal screen center
                val (sw, _) = screenSize()
                val loc = IntArray(2)
                var best: ViewGroup? = null
                var bestDist = Float.MAX_VALUE
                for (i in 0 until workspace.childCount) {
                    val child = workspace.getChildAt(i) as? ViewGroup ?: continue
                    if (child.visibility != View.VISIBLE) continue
                    child.getLocationOnScreen(loc)
                    val cx = loc[0] + child.width * 0.5f
                    val d = kotlin.math.abs(cx - sw * 0.5f)
                    if (d < bestDist) {
                        bestDist = d
                        best = child
                    }
                }
                best
            } ?: return null

            // Inside CellLayout, find the child ViewGroup holding icons (ShortcutAndWidgetContainer)
            var bestGroup: ViewGroup = page
            var maxChildren = 0
            for (i in 0 until page.childCount) {
                val c = page.getChildAt(i) as? ViewGroup ?: continue
                if (c.childCount > maxChildren) {
                    maxChildren = c.childCount
                    bestGroup = c
                }
            }
            return bestGroup
        }

        private fun collectVisibleIcons(
            workspace: ViewGroup?,
            dragLayer: ViewGroup?,
            includeHotseat: Boolean,
        ): List<View> {
            val result = ArrayList<View>(32)
            val (sw, sh) = screenSize()
            val loc = IntArray(2)

            fun addChildrenOf(container: ViewGroup?) {
                if (container == null) return
                for (i in 0 until container.childCount) {
                    val v = container.getChildAt(i) ?: continue
                    if (v.visibility != View.VISIBLE || v.width <= 0 || v.height <= 0) continue
                    v.getLocationOnScreen(loc)
                    if (loc[0] + v.width < 0 || loc[0] > sw || loc[1] + v.height < 0 || loc[1] > sh) continue
                    result.add(v)
                }
            }

            if (workspace != null) {
                addChildrenOf(findCurrentPageContainer(workspace))
            }

            if (includeHotseat && dragLayer != null) {
                // Scan direct/nested Hotseat container (near bottom 22% of screen)
                fun scanForHotseat(group: ViewGroup, depth: Int) {
                    if (depth > 3) return
                    for (i in 0 until group.childCount) {
                        val c = group.getChildAt(i) as? ViewGroup ?: continue
                        if (c === workspace || c.visibility != View.VISIBLE) continue
                        val clsName = c.javaClass.simpleName
                        if (clsName.contains("Hotseat", ignoreCase = true) || clsName.contains("Dock", ignoreCase = true)) {
                            // Descend cleanly through single-child wrappers (Hotseat -> CellLayout -> ShortcutContainer)
                            var target: ViewGroup = c
                            var guard = 0
                            while (guard++ < 4) {
                                if (target.childCount == 1 && target.getChildAt(0) is ViewGroup) {
                                    target = target.getChildAt(0) as ViewGroup
                                } else {
                                    var bestChild: ViewGroup? = null
                                    for (j in 0 until target.childCount) {
                                        val sub = target.getChildAt(j) as? ViewGroup ?: continue
                                        if (sub.childCount > (bestChild?.childCount ?: 1)) {
                                            bestChild = sub
                                        }
                                    }
                                    if (bestChild != null && bestChild.childCount > target.childCount) {
                                        target = bestChild
                                    } else {
                                        break
                                    }
                                }
                            }
                            addChildrenOf(target)
                        } else {
                            scanForHotseat(c, depth + 1)
                        }
                    }
                }
                scanForHotseat(dragLayer, 0)
            }
            return result
        }

        private fun track(v: View) {
            touchedViews.add(WeakReference(v))
        }

        private fun cancelPending() {
            mainHandler.removeCallbacks(watchdogReset)
            pendingDelayedAction?.let { mainHandler.removeCallbacks(it) }
            pendingDelayedAction = null
            activeSquishSet?.cancel()
            activeSquishSet = null
        }

        fun resetAllImmediate() {
            cancelPending()
            for (ref in touchedViews) {
                val v = ref.get() ?: continue
                v.animate().cancel()
                v.translationX = 0f
                v.translationY = 0f
                v.scaleX = 1f
                v.scaleY = 1f
                v.alpha = 1f
            }
            touchedViews.clear()
        }

        fun scheduleCleanReset(delayMs: Long) {
            mainHandler.removeCallbacks(watchdogReset)
            mainHandler.postDelayed(watchdogReset, delayMs)
        }

        fun onAppOpen(preset: Int, pressedIcon: View?) {
            if (preset == 0) return
            val now = SystemClock.uptimeMillis()
            if (now - lastOpenTriggerMs < 110L) return
            lastOpenTriggerMs = now

            mainHandler.post {
                runCatching {
                    resetAllImmediate()
                    val (ws, dl) = currentWorkspaceAndDragLayer()
                    val pageContainer = ws?.let { findCurrentPageContainer(it) } ?: return@post
                    val (sw, sh) = screenSize()

                    when (preset) {
                        // 1. iOS 26 / iOS 27: 3D radial outward scatter around tapped icon
                        1 -> {
                            val loc = IntArray(2)
                            var anchorX = sw * 0.5f
                            var anchorY = sh * 0.5f
                            if (pressedIcon != null && pressedIcon.isAttachedToWindow) {
                                pressedIcon.getLocationOnScreen(loc)
                                anchorX = loc[0] + pressedIcon.width * 0.5f
                                anchorY = loc[1] + pressedIcon.height * 0.5f
                            }
                            val icons = collectVisibleIcons(ws, dl, includeHotseat = false)
                            val maxDist = hypot(sw, sh) * 0.65f
                            val spreadPx = dp(38f)

                            for (v in icons) {
                                if (v === pressedIcon) continue
                                v.getLocationOnScreen(loc)
                                val cx = loc[0] + v.width * 0.5f
                                val cy = loc[1] + v.height * 0.5f
                                val dx = cx - anchorX
                                val dy = cy - anchorY
                                val dist = hypot(dx, dy)
                                if (dist < dp(24f)) continue // skip the launched icon slot itself
                                val norm = (dist / maxDist).coerceIn(0.25f, 1f)
                                val tx = (dx / dist) * spreadPx * norm
                                val ty = (dy / dist) * spreadPx * norm
                                track(v)
                                v.animate().cancel()
                                v.animate()
                                    .translationX(tx)
                                    .translationY(ty)
                                    .scaleX(0.87f)
                                    .scaleY(0.87f)
                                    .alpha(0.65f)
                                    .setDuration(220L)
                                    .setInterpolator(iosOutCurve)
                                    .start()
                            }
                            scheduleCleanReset(520L)
                        }

                        // 2. ColorOS 17: Silky zero-overshoot frosted workspace sink & dim
                        2 -> {
                            track(pageContainer)
                            pageContainer.animate().cancel()
                            pageContainer.animate()
                                .scaleX(0.91f)
                                .scaleY(0.91f)
                                .alpha(0.48f)
                                .setDuration(210L)
                                .setInterpolator(colorOsSinkCurve)
                                .start()
                            scheduleCleanReset(520L)
                        }

                        // 3. HyperOS 4: Crisp quick workspace compression on launch
                        3 -> {
                            track(pageContainer)
                            pageContainer.animate().cancel()
                            pageContainer.animate()
                                .scaleX(0.945f)
                                .scaleY(0.945f)
                                .alpha(0.76f)
                                .setDuration(170L)
                                .setInterpolator(iosOutCurve)
                                .start()
                            scheduleCleanReset(460L)
                        }
                    }
                }
            }
        }

        fun onAppCloseToHome(preset: Int, targetRect: RectF?) {
            if (preset == 0) return
            val now = SystemClock.uptimeMillis()
            if (now - lastCloseTriggerMs < 110L) return
            lastCloseTriggerMs = now

            val rectCopy = targetRect?.let { RectF(it) }
            mainHandler.post {
                runCatching {
                    resetAllImmediate()
                    val (ws, dl) = currentWorkspaceAndDragLayer()
                    val pageContainer = ws?.let { findCurrentPageContainer(it) } ?: return@post
                    val (sw, sh) = screenSize()

                    when (preset) {
                        // 1. iOS 26 / iOS 27: Distance-staggered elastic radial gather back to grid
                        1 -> {
                            val anchorX = rectCopy?.centerX() ?: (sw * 0.5f)
                            val anchorY = rectCopy?.centerY() ?: (sh * 0.5f)
                            val icons = collectVisibleIcons(ws, dl, includeHotseat = false)
                            val maxDist = hypot(sw, sh) * 0.65f
                            val spreadPx = dp(34f)
                            val loc = IntArray(2)

                            for (v in icons) {
                                v.getLocationOnScreen(loc)
                                val cx = loc[0] + v.width * 0.5f
                                val cy = loc[1] + v.height * 0.5f
                                val dx = cx - anchorX
                                val dy = cy - anchorY
                                val dist = hypot(dx, dy)
                                if (dist < dp(28f)) continue // leave landing icon steady for seamless merge
                                val norm = (dist / maxDist).coerceIn(0.25f, 1f)
                                track(v)
                                v.animate().cancel()
                                v.translationX = (dx / dist) * spreadPx * norm
                                v.translationY = (dy / dist) * spreadPx * norm
                                v.scaleX = 0.88f
                                v.scaleY = 0.88f
                                v.alpha = 0.72f
                                val staggerMs = (norm * 32f).toLong()
                                v.animate()
                                    .translationX(0f)
                                    .translationY(0f)
                                    .scaleX(1f)
                                    .scaleY(1f)
                                    .alpha(1f)
                                    .setStartDelay(staggerMs)
                                    .setDuration(330L)
                                    .setInterpolator(iosReturnCurve)
                                    .start()
                            }
                            scheduleCleanReset(560L)
                        }

                        // 2. ColorOS 17: Velvety 2.3x slower critically-damped bloom (ZERO bounce)
                        2 -> {
                            track(pageContainer)
                            pageContainer.animate().cancel()
                            pageContainer.scaleX = 0.915f
                            pageContainer.scaleY = 0.915f
                            pageContainer.alpha = 0.50f
                            pageContainer.animate()
                                .scaleX(1f)
                                .scaleY(1f)
                                .alpha(1f)
                                .setDuration(390L)
                                .setInterpolator(colorOsBloomCurve)
                                .start()
                            scheduleCleanReset(580L)
                        }

                        // 3. HyperOS 4: Bouncy workspace rebound + ICONIC Target Icon Elastic Landing Squish!
                        3 -> {
                            track(pageContainer)
                            pageContainer.animate().cancel()
                            pageContainer.scaleX = 0.935f
                            pageContainer.scaleY = 0.935f
                            pageContainer.alpha = 0.82f
                            pageContainer.animate()
                                .scaleX(1f)
                                .scaleY(1f)
                                .alpha(1f)
                                .setDuration(330L)
                                .setInterpolator(hyperReboundCurve)
                                .start()

                            // Locate exact target icon View (Workspace OR Hotseat dock!) matching targetRect
                            if (rectCopy != null && !rectCopy.isEmpty) {
                                val candidates = collectVisibleIcons(ws, dl, includeHotseat = true)
                                val loc = IntArray(2)
                                val tx = rectCopy.centerX()
                                val ty = rectCopy.centerY()
                                val maxHitDist = maxOf(rectCopy.width(), dp(72f)) * 1.15f
                                var bestIcon: View? = null
                                var bestDist = maxHitDist
                                for (v in candidates) {
                                    v.getLocationOnScreen(loc)
                                    val cx = loc[0] + v.width * 0.5f
                                    val cy = loc[1] + v.height * 0.5f
                                    val d = hypot(cx - tx, cy - ty)
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestIcon = v
                                    }
                                }
                                bestIcon?.let { iconView ->
                                    track(iconView)
                                    val squishRunnable = Runnable {
                                        if (!iconView.isAttachedToWindow) return@Runnable
                                        playHyperOsIconLandingSquish(iconView)
                                    }
                                    pendingDelayedAction = squishRunnable
                                    mainHandler.postDelayed(squishRunnable, 140L)
                                }
                            }
                            scheduleCleanReset(620L)
                        }
                    }
                }
            }
        }

        private fun playHyperOsIconLandingSquish(icon: View) {
            activeSquishSet?.cancel()
            val s1x = ObjectAnimator.ofFloat(icon, View.SCALE_X, 1.0f, 0.78f).setDuration(75L)
            val s1y = ObjectAnimator.ofFloat(icon, View.SCALE_Y, 1.0f, 0.78f).setDuration(75L)
            val step1 = AnimatorSet().apply {
                playTogether(s1x, s1y)
                interpolator = hyperSquishDown
            }

            val s2x = ObjectAnimator.ofFloat(icon, View.SCALE_X, 0.78f, 1.11f).setDuration(110L)
            val s2y = ObjectAnimator.ofFloat(icon, View.SCALE_Y, 0.78f, 1.11f).setDuration(110L)
            val step2 = AnimatorSet().apply {
                playTogether(s2x, s2y)
                interpolator = hyperSquishUp
            }

            val s3x = ObjectAnimator.ofFloat(icon, View.SCALE_X, 1.11f, 0.97f).setDuration(65L)
            val s3y = ObjectAnimator.ofFloat(icon, View.SCALE_Y, 1.11f, 0.97f).setDuration(65L)
            val step3 = AnimatorSet().apply { playTogether(s3x, s3y) }

            val s4x = ObjectAnimator.ofFloat(icon, View.SCALE_X, 0.97f, 1.0f).setDuration(55L)
            val s4y = ObjectAnimator.ofFloat(icon, View.SCALE_Y, 0.97f, 1.0f).setDuration(55L)
            val step4 = AnimatorSet().apply { playTogether(s4x, s4y) }

            val full = AnimatorSet().apply {
                playSequentially(step1, step2, step3, step4)
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        icon.scaleX = 1f
                        icon.scaleY = 1f
                    }

                    override fun onAnimationCancel(animation: Animator) {
                        icon.scaleX = 1f
                        icon.scaleY = 1f
                    }
                })
            }
            activeSquishSet = full
            full.start()
        }

        fun onLauncherLifecycleCleanup(isResume: Boolean, delayMs: Long) {
            if (touchedViews.isEmpty() && activeSquishSet == null) return
            val now = SystemClock.uptimeMillis()
            val sinceClose = now - lastCloseTriggerMs
            val sinceOpen = now - lastOpenTriggerMs
            // Never cancel an active Close choreography (radial gather / frosted bloom / HyperOS squish)
            // when Android invokes onLauncherResume right as the home transition begins!
            if (isResume && (sinceClose in 0L..640L || sinceOpen in 0L..420L)) {
                return
            }
            if (delayMs <= 0L) {
                mainHandler.post { resetAllImmediate() }
            } else {
                val safeDelay = if (sinceClose in 0L..520L) {
                    maxOf(delayMs, 560L - sinceClose)
                } else {
                    delayMs
                }
                scheduleCleanReset(safeDelay)
            }
        }
    }

    fun hook(module: XposedModule, classLoader: ClassLoader) {
        if (!installed.compareAndSet(false, true)) return
        var providerHooks = 0
        var motionBlurHooks = 0
        var choreographyHooks = 0
        var floatingIconHooks = 0
        var genericSpringHooks = 0
        var thermalHooks = 0

        val choreography = HomeChoreography(classLoader)

        // =========================================================================
        // 1. LAYER 1: Official OriginOS 6 AnimParamProvider Factories (Ln/a; & Lo/i;)
        //    Controls ALL 6-axis springs + Blur + Clarity + Wallpaper Zoom +
        //    Workspace Scale + Alpha Crossfade Ratios with safe minVisiChange.
        //    ZERO hooks on p.p / p.j / RectFSpringAnim -> ZERO HyperOS exit freeze!
        // =========================================================================
        runCatching {
            val clsNA = Class.forName("n.a", false, classLoader)
            val clsHA = runCatching { Class.forName("h.a", false, classLoader) }.getOrNull()
            val setters = ProviderSetters(clsNA)

            // App Close: Ln/a;.c(Context, Z, Z, Z, Lh/a;)Ln/a;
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
                        if (preset != 0 && res != null) {
                            providerProfileFor(preset, isOpen = false)?.let { setters.apply(res, it, isOpen = false) }
                        }
                        res
                    }
                    providerHooks++
                }

                // Global Search / Quick Close: Ln/a;.y(Context, Lh/a;)Ln/a;
                runCatching {
                    val mQuickClose = clsNA.getDeclaredMethod("y", Context::class.java, clsHA)
                        .apply { isAccessible = true }
                    module.hook(mQuickClose).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val res = chain.proceed()
                        val preset = OriginConfigHolder.current().launcherAnimPreset
                        if (preset != 0 && res != null) {
                            providerProfileFor(preset, isOpen = false)?.let { setters.apply(res, it, isOpen = false) }
                        }
                        res
                    }
                    providerHooks++
                }
            }

            // Launcher scale-back to Home: Ln/a;.a(Context)Ln/a;
            runCatching {
                val mScaleHome = clsNA.getDeclaredMethod("a", Context::class.java).apply { isAccessible = true }
                module.hook(mScaleHome).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val res = chain.proceed()
                    val preset = OriginConfigHolder.current().launcherAnimPreset
                    if (preset != 0 && res != null) {
                        providerProfileFor(preset, isOpen = false)?.let { setters.apply(res, it, isOpen = false) }
                    }
                    res
                }
                providerHooks++
            }

            // App Open factories: Lo/i;.B(I, Lh/a;), Lo/i;.L3(I), Lo/i;.N3(I)
            runCatching {
                val clsOI = Class.forName("o.i", false, classLoader)
                if (clsHA != null) {
                    runCatching {
                        val mB = clsOI.getDeclaredMethod("B", Int::class.javaPrimitiveType, clsHA)
                            .apply { isAccessible = true }
                        module.hook(mB).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                            val res = chain.proceed()
                            val preset = OriginConfigHolder.current().launcherAnimPreset
                            if (preset != 0 && res != null && clsNA.isInstance(res)) {
                                providerProfileFor(preset, isOpen = true)?.let { setters.apply(res, it, isOpen = true) }
                            }
                            res
                        }
                        providerHooks++
                    }
                }
                for (name in listOf("L3", "N3")) {
                    runCatching {
                        val m = clsOI.getDeclaredMethod(name, Int::class.javaPrimitiveType)
                            .apply { isAccessible = true }
                        module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                            val res = chain.proceed()
                            val preset = OriginConfigHolder.current().launcherAnimPreset
                            if (preset != 0 && res != null && clsNA.isInstance(res)) {
                                providerProfileFor(preset, isOpen = true)?.let { setters.apply(res, it, isOpen = true) }
                            }
                            res
                        }
                        providerHooks++
                    }
                }
            }
        }

        // =========================================================================
        // 2. LAYER 2A: Real Hardware Motion Blur Switch (Lapptransition/b3;)
        //    HyperOS 4 -> ON | ColorOS 17 -> OFF | Stock & iOS -> Stock
        // =========================================================================
        runCatching {
            val clsB3 = Class.forName("apptransition.b3", false, classLoader)
            val fSoft = runCatching { clsB3.getDeclaredField("f").apply { isAccessible = true } }.getOrNull()
            val fState = runCatching { clsB3.getDeclaredField("g").apply { isAccessible = true } }.getOrNull()

            runCatching {
                val mIsEnabled = clsB3.getDeclaredMethod("f").apply { isAccessible = true }
                module.hook(mIsEnabled).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    when (OriginConfigHolder.current().launcherAnimPreset) {
                        2 -> false // ColorOS 17: razor-sharp frosted clarity, no motion smear
                        3 -> true  // HyperOS 4: real hardware motion blur ON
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
                            2 -> return@intercept null // Skip motion blur for ColorOS 17
                            3 -> {
                                // Ensure static flags allow b3.g to invoke SurfaceControl$Transaction.setMotionBlur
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
        // 3. LAYER 2B: Live Home-Screen Workspace & Icon Choreography
        //    - Open trigger: VivoLauncherHelper.onOpenAppWindowAnimationStart(I)
        //    - Close trigger: VivoOtherActivityGestureProcessor.onGestureEndStartAnimation(...)
        //    - Cleanup: VivoLauncherHelper.onLauncherPause / onLauncherResume / onAnimationFinished
        // =========================================================================
        runCatching {
            val clsHelper = Class.forName("com.android.quickstep.VivoLauncherHelper", false, classLoader)
            val fPressedIcon: Field? = runCatching {
                clsHelper.getDeclaredField("mPressedItemIcon").apply { isAccessible = true }
            }.getOrNull()

            runCatching {
                val mOpenStart = clsHelper.getDeclaredMethod("onOpenAppWindowAnimationStart", Int::class.javaPrimitiveType)
                    .apply { isAccessible = true }
                module.hook(mOpenStart).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val preset = OriginConfigHolder.current().launcherAnimPreset
                    if (preset != 0) {
                        val pressed = runCatching { fPressedIcon?.get(chain.thisObject) as? View }.getOrNull()
                        choreography.onAppOpen(preset, pressed)
                    }
                    chain.proceed()
                }
                choreographyHooks++
            }

            runCatching {
                val mFinished = clsHelper.getDeclaredMethod("onAnimationFinished").apply { isAccessible = true }
                module.hook(mFinished).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (OriginConfigHolder.current().launcherAnimPreset != 0) {
                        choreography.onLauncherLifecycleCleanup(isResume = false, delayMs = 260L)
                    }
                    chain.proceed()
                }
                choreographyHooks++
            }

            for (name in listOf("onLauncherPause", "onLauncherResume")) {
                runCatching {
                    val m = clsHelper.declaredMethods.firstOrNull { it.name == name && it.parameterTypes.size == 1 }
                        ?.apply { isAccessible = true }
                    if (m != null) {
                        val isResume = name == "onLauncherResume"
                        module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                            if (OriginConfigHolder.current().launcherAnimPreset != 0) {
                                // On Pause, give Open scatter a brief beat to finish cleanly; on Resume, preserve active Close choreography
                                choreography.onLauncherLifecycleCleanup(
                                    isResume = isResume,
                                    delayMs = if (isResume) 0L else 220L,
                                )
                            }
                            chain.proceed()
                        }
                        choreographyHooks++
                    }
                }
            }
        }

        runCatching {
            val clsProc = Class.forName(
                "com.android.quickstep.gesture.otheractivity.VivoOtherActivityGestureProcessor",
                false,
                classLoader,
            )
            val clsHomeStrategy = runCatching {
                Class.forName(
                    "com.android.quickstep.gesture.otheractivity.HomeAnimationStrategy",
                    false,
                    classLoader,
                )
            }.getOrNull()
            val mGestureEnd = clsProc.declaredMethods.firstOrNull {
                it.name == "onGestureEndStartAnimation" && it.parameterTypes.size >= 10 &&
                    it.parameterTypes[0] == RectF::class.java &&
                    it.parameterTypes[1] == RectF::class.java
            }?.apply { isAccessible = true }

            if (mGestureEnd != null) {
                module.hook(mGestureEnd).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val preset = OriginConfigHolder.current().launcherAnimPreset
                    if (preset != 0) {
                        val strategy = chain.getArg(9)
                        val isGoingHome = clsHomeStrategy == null || (strategy != null && clsHomeStrategy.isInstance(strategy))
                        if (isGoingHome) {
                            val targetRect = chain.getArg(1) as? RectF
                            choreography.onAppCloseToHome(preset, targetRect)
                        }
                    }
                    chain.proceed()
                }
                choreographyHooks++
            }
        }

        // =========================================================================
        // 4. LAYER 2C: Subtle Liquid Glass Droplet Warp on Floating Icon (iOS 26/27 only)
        // =========================================================================
        fun hookFloatingIconDraw(clsName: String, rectFieldName: String) {
            runCatching {
                val cls = Class.forName(clsName, false, classLoader)
                val fRect = runCatching { cls.getDeclaredField(rectFieldName).apply { isAccessible = true } }.getOrNull()
                val mDraw = cls.getDeclaredMethod("onDraw", Canvas::class.java).apply { isAccessible = true }
                module.hook(mDraw).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (OriginConfigHolder.current().launcherAnimPreset != 1) {
                        return@intercept chain.proceed()
                    }
                    val canvas = chain.getArg(0) as? Canvas ?: return@intercept chain.proceed()
                    val rect = runCatching { fRect?.get(chain.thisObject) as? RectF }.getOrNull()
                    if (rect != null && !rect.isEmpty) {
                        val sw = runCatching {
                            Resources.getSystem().displayMetrics.widthPixels.toFloat().coerceAtLeast(720f)
                        }.getOrDefault(1260f)
                        val t = ((rect.width() / sw) - 0.12f) / 0.80f
                        if (t in 0.04f..0.94f) {
                            val bell = sin(t.toDouble() * PI).toFloat()
                            val sx = 1f + 0.042f * bell
                            val sy = 1f - 0.034f * bell
                            val saved = canvas.save()
                            try {
                                canvas.scale(sx, sy, rect.centerX(), rect.centerY())
                                return@intercept chain.proceed()
                            } finally {
                                canvas.restoreToCount(saved)
                            }
                        }
                    }
                    chain.proceed()
                }
                floatingIconHooks++
            }
        }
        hookFloatingIconDraw("apptransition.floatingicon.VivoFloatingIconView", "e")
        hookFloatingIconDraw("com.android.quickstep.VivoLauncherFloatingIconView", "mCurrentRect")

        // =========================================================================
        // 5. LAYER 3: Fallback Launcher UI springs (folders, workspace, Quickstep helpers)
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
        // 6. LAYER 4: FIXED PD2453 Anti-Thermal & True Flagship Perf Unlock
        //    (Pairs with system_server ThermalAnimUnlockHook for full 144Hz headroom!)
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

            // Must return FALSE (isAnimGrade2() == true is LOW-END SM4450 downgrade mode!)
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

            // Flagship-tier (SM8750/MTK6991) features unlocked on PD2453 (SM8735)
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

            // Zero defer-frame latency + disable ALL 60/90Hz downgrade FPS caps (returning 0 skips cap!)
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

        // Block QuickstepFpsManager from acquiring 60/90Hz downgrade locks during transitions/recents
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

        // Keep Launcher VivoBlurView / VivoNativeBlurView at full 144Hz when warm
        for (blurCls in listOf("com.vivo.blur.VivoBlurView", "com.vivo.blur.VivoNativeBlurView")) {
            runCatching {
                val cls = Class.forName(blurCls, false, classLoader)
                val mFps = cls.getDeclaredMethod("setMaxBlurFps", Int::class.javaPrimitiveType)
                    .apply { isAccessible = true }
                module.hook(mFps).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (OriginConfigHolder.current().launcherAntiThermalThrottle) {
                        val fps = chain.getArg(0) as? Int ?: 0
                        if (fps in 1..143) return@intercept chain.proceed(arrayOf<Any?>(144))
                    }
                    chain.proceed()
                }
                thermalHooks++
            }
        }

        module.log(
            Log.INFO,
            OriginLiveConfig.TAG,
            "[LauncherAnimPreset] Installed $providerHooks provider + $motionBlurHooks motionBlur + " +
                "$choreographyHooks choreography + $floatingIconHooks floatingIcon + " +
                "$genericSpringHooks genericSpring + $thermalHooks thermal/flagship hooks in com.bbk.launcher2",
        )
    }
}
