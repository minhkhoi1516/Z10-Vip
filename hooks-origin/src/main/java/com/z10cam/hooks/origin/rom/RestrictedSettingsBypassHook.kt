package com.z10cam.hooks.origin.rom

import android.util.Log
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bypasses Android 16 Enhanced Confirmation Mode (ECM) and OriginOS 6 `PER_PACKAGE_PROTECTED_SETTINGS_VIVO`
 * "Restricted setting" locks for sideloaded APKs (Accessibility, Notification Listener, Usage Access,
 * Display Over Apps, Device Admin) — verified directly against PD2453:
 * - `/apex/com.android.permission/javalib/service-permission.jar` (`com.android.ecm.EnhancedConfirmationService$Stub`)
 * - `/apex/com.android.permission/javalib/framework-permission-s.jar` (`android.app.ecm.EnhancedConfirmationManager`)
 * - `Settings_os6.apk` (`com.android.settingslib.spaprivileged.model.enterprise.EnhancedConfirmation`)
 *
 * Handles both `SYSTEMSERVERCLASSPATH` and Android 15/16 `STANDALONE_SYSTEMSERVER_JARS` APEX loading
 * via `SystemServiceManager.loadClassFromLoader(String, ClassLoader)`.
 */
object RestrictedSettingsBypassHook {

    private val systemServerInstalled = AtomicBoolean(false)
    private val stubHooksInstalled = AtomicBoolean(false)
    private val settingsInstalled = AtomicBoolean(false)

    private const val ECM_SERVICE_CLASS = "com.android.ecm.EnhancedConfirmationService"
    private const val ECM_STUB_CLASS = "com.android.ecm.EnhancedConfirmationService\$Stub"

    fun hookSystemServer(module: XposedModule, classLoader: ClassLoader) {
        if (!systemServerInstalled.compareAndSet(false, true)) return

        // Fast path: service-permission.jar is already on system_server classpath
        if (installStubHooks(module, classLoader) > 0) return

        // Standalone APEX jar path: intercept SystemServiceManager.loadClassFromLoader(className, apexLoader)
        runCatching {
            val ssmCls = Class.forName("com.android.server.SystemServiceManager", false, classLoader)
            ssmCls.declaredMethods
                .filter { it.name == "loadClassFromLoader" && it.parameterCount == 2 }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            val clsName = chain.getArg(0) as? String
                            val loader = chain.getArg(1) as? ClassLoader
                            val res = chain.proceed()
                            if (clsName == ECM_SERVICE_CLASS && loader != null && !stubHooksInstalled.get()) {
                                installStubHooks(module, loader)
                            }
                            res
                        }
                }
            module.log(Log.INFO, OriginLiveConfig.TAG, "[RestrictedSettingsBypass] Watching SystemServiceManager for standalone permission APEX")
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "[RestrictedSettingsBypass] SystemServiceManager watch failed: ${t.message}")
        }
    }

    private fun installStubHooks(module: XposedModule, classLoader: ClassLoader): Int {
        val stubCls = runCatching {
            Class.forName(ECM_STUB_CLASS, false, classLoader)
        }.getOrNull() ?: return 0

        if (!stubHooksInstalled.compareAndSet(false, true)) return 0

        var hookedCount = 0
        runCatching {
            stubCls.declaredMethods.forEach { m ->
                when (m.name) {
                    "isRestricted", "isPackageEcmGuarded" -> {
                        if (m.returnType == Boolean::class.javaPrimitiveType) {
                            m.isAccessible = true
                            module.hook(m)
                                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                                .intercept { chain ->
                                    val cfg = OriginConfigHolder.current()
                                    if (cfg.bypassRestrictedSettings) {
                                        return@intercept false
                                    }
                                    chain.proceed()
                                }
                            hookedCount++
                        }
                    }

                    "isClearRestrictionAllowed" -> {
                        if (m.returnType == Boolean::class.javaPrimitiveType) {
                            m.isAccessible = true
                            module.hook(m)
                                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                                .intercept { chain ->
                                    val cfg = OriginConfigHolder.current()
                                    if (cfg.bypassRestrictedSettings) {
                                        return@intercept true
                                    }
                                    chain.proceed()
                                }
                            hookedCount++
                        }
                    }

                    "getRestrictionReason" -> {
                        if (m.returnType == String::class.java) {
                            m.isAccessible = true
                            module.hook(m)
                                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                                .intercept { chain ->
                                    val cfg = OriginConfigHolder.current()
                                    if (cfg.bypassRestrictedSettings) {
                                        return@intercept null
                                    }
                                    chain.proceed()
                                }
                            hookedCount++
                        }
                    }
                }
            }
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "[RestrictedSettingsBypass] EnhancedConfirmationService\$Stub hook failed: ${t.message}")
        }

        module.log(Log.INFO, OriginLiveConfig.TAG, "[RestrictedSettingsBypass] Installed $hookedCount hooks on EnhancedConfirmationService\$Stub")
        return hookedCount
    }

    fun hookSettings(module: XposedModule, classLoader: ClassLoader) {
        if (!settingsInstalled.compareAndSet(false, true)) return

        var hookedCount = 0

        // 1. android.app.ecm.EnhancedConfirmationManager in Settings process
        runCatching {
            val ecmCls = Class.forName("android.app.ecm.EnhancedConfirmationManager", false, classLoader)
            ecmCls.declaredMethods.forEach { m ->
                if (m.returnType != Boolean::class.javaPrimitiveType) return@forEach
                when (m.name) {
                    "isRestricted" -> {
                        m.isAccessible = true
                        module.hook(m)
                            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                            .intercept { chain ->
                                val cfg = OriginConfigHolder.current()
                                if (cfg.bypassRestrictedSettings) {
                                    return@intercept false
                                }
                                chain.proceed()
                            }
                        hookedCount++
                    }

                    "isClearRestrictionAllowed" -> {
                        m.isAccessible = true
                        module.hook(m)
                            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                            .intercept { chain ->
                                val cfg = OriginConfigHolder.current()
                                if (cfg.bypassRestrictedSettings) {
                                    return@intercept true
                                }
                                chain.proceed()
                            }
                        hookedCount++
                    }
                }
            }
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "[RestrictedSettingsBypass] EnhancedConfirmationManager hook failed: ${t.message}")
        }

        // 2. Settings SPA EnhancedConfirmation.isRestrictedSettingAllowed(): java.lang.Boolean -> TRUE
        runCatching {
            val spaEcmCls = Class.forName(
                "com.android.settingslib.spaprivileged.model.enterprise.EnhancedConfirmation",
                false,
                classLoader,
            )
            spaEcmCls.declaredMethods
                .filter { it.name == "isRestrictedSettingAllowed" && it.parameterCount == 0 }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            val cfg = OriginConfigHolder.current()
                            if (cfg.bypassRestrictedSettings) {
                                return@intercept java.lang.Boolean.TRUE
                            }
                            chain.proceed()
                        }
                    hookedCount++
                }
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "[RestrictedSettingsBypass] SPA EnhancedConfirmation hook failed: ${t.message}")
        }

        module.log(Log.INFO, OriginLiveConfig.TAG, "[RestrictedSettingsBypass] Installed $hookedCount hooks in Settings")
    }
}
