package com.z10cam.hooks.origin.rom

import android.util.Log
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Removes Android 16 / OriginOS 6 Safe Media Volume warnings, Bluetooth/USB-C headphone volume
 * auto-lowering caps, and Computed Sound Dose (CSD) volume nag dialogs — verified directly against
 * PD2453 `services.jar[classes.dex]`:
 *
 * Exact PD2453 targets:
 * 1. `com.android.server.audio.AudioService.displaySafeVolumeWarning(): boolean` -> `false`
 * 2. `com.android.server.audio.AudioService.isVolumeProtectOpen(): boolean` -> `false`
 * 3. `com.android.server.audio.VivoAudioServiceExtension.isSafeMediaVolumeSupport(String): boolean` -> `false`
 * 4. `com.android.server.audio.SoundDoseHelper`:
 *    - `willDisplayWarningAfterCheckVolume(int, int, int, int): boolean` -> `false`
 *    - `raiseVolumeDisplaySafeMediaVolume(int, int, int, int): boolean` -> `false`
 *    - `isCsdEnabled(): boolean` / `isCsdAsAFeatureEnabled(): boolean` -> `false`
 *    - `enforceSafeMediaVolume(String): void` / `enforceSafeMediaVolumeIfActive(String): void` -> no-op
 */
object SafeMediaVolumeUnlockHook {

    private val installed = AtomicBoolean(false)

    fun hookSystemServer(module: XposedModule, classLoader: ClassLoader) {
        if (!installed.compareAndSet(false, true)) return

        var hookedCount = 0

        // 1. AudioService: displaySafeVolumeWarning() & isVolumeProtectOpen() -> false
        runCatching {
            val asCls = Class.forName("com.android.server.audio.AudioService", false, classLoader)
            asCls.declaredMethods
                .filter {
                    (it.name == "displaySafeVolumeWarning" || it.name == "isVolumeProtectOpen") &&
                        it.parameterCount == 0 &&
                        it.returnType == Boolean::class.javaPrimitiveType
                }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            val cfg = OriginConfigHolder.current()
                            if (cfg.disableSafeMediaVolume) {
                                return@intercept false
                            }
                            chain.proceed()
                        }
                    hookedCount++
                }
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "[SafeMediaVolume] AudioService hook failed: ${t.message}")
        }

        // 2. VivoAudioServiceExtension.isSafeMediaVolumeSupport(String) -> false
        runCatching {
            val extCls = Class.forName("com.android.server.audio.VivoAudioServiceExtension", false, classLoader)
            extCls.declaredMethods
                .filter { it.name == "isSafeMediaVolumeSupport" && it.returnType == Boolean::class.javaPrimitiveType }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            val cfg = OriginConfigHolder.current()
                            if (cfg.disableSafeMediaVolume) {
                                return@intercept false
                            }
                            chain.proceed()
                        }
                    hookedCount++
                }
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "[SafeMediaVolume] VivoAudioServiceExtension hook failed: ${t.message}")
        }

        // 3. SoundDoseHelper: warnings, CSD, and auto-lowering enforcement
        runCatching {
            val sdhCls = Class.forName("com.android.server.audio.SoundDoseHelper", false, classLoader)
            val falseBooleanMethods = setOf(
                "willDisplayWarningAfterCheckVolume",
                "raiseVolumeDisplaySafeMediaVolume",
                "isCsdEnabled",
                "isCsdAsAFeatureEnabled",
            )
            val noopVoidMethods = setOf(
                "enforceSafeMediaVolume",
                "enforceSafeMediaVolumeIfActive",
            )
            sdhCls.declaredMethods.forEach { m ->
                when {
                    m.name in falseBooleanMethods && m.returnType == Boolean::class.javaPrimitiveType -> {
                        m.isAccessible = true
                        module.hook(m)
                            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                            .intercept { chain ->
                                val cfg = OriginConfigHolder.current()
                                if (cfg.disableSafeMediaVolume) {
                                    return@intercept false
                                }
                                chain.proceed()
                            }
                        hookedCount++
                    }

                    m.name in noopVoidMethods && m.returnType == Void.TYPE -> {
                        m.isAccessible = true
                        module.hook(m)
                            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                            .intercept { chain ->
                                val cfg = OriginConfigHolder.current()
                                if (cfg.disableSafeMediaVolume) {
                                    return@intercept null
                                }
                                chain.proceed()
                            }
                        hookedCount++
                    }
                }
            }
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "[SafeMediaVolume] SoundDoseHelper hook failed: ${t.message}")
        }

        module.log(Log.INFO, OriginLiveConfig.TAG, "[SafeMediaVolume] Installed $hookedCount hooks in system_server")
    }
}
