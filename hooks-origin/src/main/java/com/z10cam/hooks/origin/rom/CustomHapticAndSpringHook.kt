package com.z10cam.hooks.origin.rom

import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.View
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.ConcurrentHashMap

/**
 * Custom X-axis Haptic & Island Spring Physics (`com.vivo.systemuiplugin` / `com.android.systemui`):
 * - Zero background CPU/threads: fires 1 crisp linear-motor click/tick ONLY on real expand/collapse via `MusicCoverFlipHook`.
 * - Tunes Origin Island `SpringForce` stiffness/damping to match `islandSpringPreset` across all loaded ClassLoaders.
 */
object CustomHapticAndSpringHook {

    private val hookedLoaders = ConcurrentHashMap.newKeySet<Int>()

    @Volatile
    private var lastHapticMs = 0L

    fun hook(module: XposedModule, classLoader: ClassLoader) {
        if (!hookedLoaders.add(System.identityHashCode(classLoader))) return
        var hooks = 0

        // Island Spring Physics preset on androidx SpringForce inside SystemUI / SystemUIPlugin
        runCatching {
            val sfCls = Class.forName("androidx.dynamicanimation.animation.SpringForce", false, classLoader)
            runCatching {
                val mStiff = sfCls.getDeclaredMethod("setStiffness", Float::class.javaPrimitiveType)
                    .apply { isAccessible = true }
                module.hook(mStiff).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val preset = OriginConfigHolder.current().islandSpringPreset
                    if (preset > 0) {
                        val orig = (chain.getArg(0) as? Float) ?: return@intercept chain.proceed()
                        if (orig in 30f..3000f) {
                            val mul = when (preset) {
                                1 -> 1.42f // iOS 26/27 snappy
                                2 -> 0.84f // Silky soft
                                else -> 1.12f // Alive bounce
                            }
                            return@intercept chain.proceed(arrayOf<Any?>((orig * mul).coerceIn(120f, 1200f)))
                        }
                    }
                    chain.proceed()
                }
                hooks++
            }
            runCatching {
                val mDamp = sfCls.getDeclaredMethod("setDampingRatio", Float::class.javaPrimitiveType)
                    .apply { isAccessible = true }
                module.hook(mDamp).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val preset = OriginConfigHolder.current().islandSpringPreset
                    if (preset > 0) {
                        val orig = (chain.getArg(0) as? Float) ?: return@intercept chain.proceed()
                        if (orig in 0.25f..1.4f) {
                            val d = when (preset) {
                                1 -> 0.88f
                                2 -> 0.96f
                                else -> 0.72f
                            }
                            return@intercept chain.proceed(arrayOf<Any?>(d))
                        }
                    }
                    chain.proceed()
                }
                hooks++
            }
        }

        if (hooks > 0) {
            module.log(Log.INFO, OriginLiveConfig.TAG, "[CustomHapticSpring] Installed $hooks hooks in SystemUI/Plugin")
        }
    }

    /** Called directly from MusicCoverFlipHook when IslandMusicWidget actually expands or collapses. */
    @JvmStatic
    fun triggerIslandHaptic(view: View?, heavy: Boolean) {
        if (view == null || !OriginConfigHolder.current().customHapticEnabled) return
        val now = SystemClock.uptimeMillis()
        if (now - lastHapticMs < 140L) return
        lastHapticMs = now
        runCatching {
            val vib = view.context.getSystemService(Vibrator::class.java)
            if (vib != null && vib.hasVibrator() && Build.VERSION.SDK_INT >= 29) {
                val effect = VibrationEffect.createPredefined(
                    if (heavy) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK,
                )
                vib.vibrate(effect)
            } else {
                view.performHapticFeedback(
                    if (heavy) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CLOCK_TICK,
                )
            }
        }
    }
}
