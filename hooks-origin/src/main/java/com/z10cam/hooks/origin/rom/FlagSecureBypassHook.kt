package com.z10cam.hooks.origin.rom

import android.util.Log
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Strict per-app whitelist `FLAG_SECURE` & Sensitive Content capture bypass verified directly
 * against PD2453 Android 16 `services.jar[classes3.dex]` (`WindowState.java:1684-1695`):
 *
 * Security design (NEVER global!):
 * - Does NOT disable secure windows globally (`getDisableSecureWindows()` and
 *   `DisplayContent.hasSecureWindowOnScreen()` remain completely stock).
 * - Only overrides `WindowState.isSecureLocked()` -> `false` and silences
 *   `WindowManagerService.showToastIfBlockingScreenCapture(WindowState)` when the window's
 *   owning package (`WindowState.getOwningPackage()`) is explicitly listed in
 *   `OriginSystemConfig.flagSecureWhitelistPackages`.
 * - Banking apps, OTP dialogs, password managers, and all unselected apps retain 100% stock
 *   Android 16 + OriginOS 6 screen security.
 */
object FlagSecureBypassHook {

    private val installed = AtomicBoolean(false)

    fun hookSystemServer(module: XposedModule, classLoader: ClassLoader) {
        if (!installed.compareAndSet(false, true)) return

        var hookedCount = 0
        var mGetOwningPackage: Method? = null

        // 1. WindowState.isSecureLocked() -> false ONLY when owning package is in user's whitelist
        runCatching {
            val wsCls = Class.forName("com.android.server.wm.WindowState", false, classLoader)
            mGetOwningPackage = runCatching {
                wsCls.getDeclaredMethod("getOwningPackage").apply { isAccessible = true }
            }.getOrNull() ?: runCatching {
                wsCls.getMethod("getOwningPackage").apply { isAccessible = true }
            }.getOrNull()

            if (mGetOwningPackage == null) {
                module.log(Log.WARN, OriginLiveConfig.TAG, "[FlagSecureBypass] WindowState.getOwningPackage() not found; skipping for safety")
                return
            }

            wsCls.declaredMethods
                .filter { it.name == "isSecureLocked" && it.parameterCount == 0 && it.returnType == Boolean::class.javaPrimitiveType }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            val cfg = OriginConfigHolder.current()
                            if (cfg.disableFlagSecure && cfg.flagSecureWhitelistPackages.isNotEmpty()) {
                                val self = chain.thisObject
                                if (self != null) {
                                    val pkg = runCatching { mGetOwningPackage?.invoke(self) as? String }.getOrNull()
                                    if (!pkg.isNullOrBlank() && pkg in cfg.flagSecureWhitelistPackages) {
                                        return@intercept false
                                    }
                                }
                            }
                            chain.proceed()
                        }
                    hookedCount++
                }
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "[FlagSecureBypass] WindowState hook failed: ${t.message}")
        }

        // 2. WindowManagerService.showToastIfBlockingScreenCapture(WindowState) -> silence ONLY for whitelisted app
        runCatching {
            val wmsCls = Class.forName("com.android.server.wm.WindowManagerService", false, classLoader)
            wmsCls.declaredMethods
                .filter { it.name == "showToastIfBlockingScreenCapture" && it.parameterCount == 1 && it.returnType == Void.TYPE }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            val cfg = OriginConfigHolder.current()
                            if (cfg.disableFlagSecure && cfg.flagSecureWhitelistPackages.isNotEmpty()) {
                                val ws = chain.getArg(0)
                                if (ws != null) {
                                    val pkg = runCatching { mGetOwningPackage?.invoke(ws) as? String }.getOrNull()
                                    if (!pkg.isNullOrBlank() && pkg in cfg.flagSecureWhitelistPackages) {
                                        return@intercept null
                                    }
                                }
                            }
                            chain.proceed()
                        }
                    hookedCount++
                }
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "[FlagSecureBypass] WindowManagerService toast hook failed: ${t.message}")
        }

        module.log(Log.INFO, OriginLiveConfig.TAG, "[FlagSecureBypass] Installed $hookedCount per-app whitelist hooks in system_server")
    }
}
