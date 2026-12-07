package com.z10cam.hooks.origin.rom

import android.util.Log
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Verified PD2453 CN OriginOS 6 All-Apps Notification Badge Unlock.
 *
 * Bytecode-verified against PD2453 `vivo-services.jar`, `services.jar`, and `SystemUIPlugin.apk`:
 * - On CN OriginOS 6 (`IS_VOS == false`), `VivoPreferencesHelperImpl.supportBadge(pkg)` returns
 *   `true` ONLY if the app declares Vivo's CN-only permission `com.vivo.notification.permission.BADGE_ICON`
 *   or sits in the hardcoded 64-app `mBadgeSupportWhiteList` — blocking international apps
 *   (Discord, Telegram, Messenger, Gmail, Zalo, etc.) from showing the "Badge" option in
 *   App Notification Reminder Mode (`VivoRemindTypePreference`) and desktop icon badges.
 * - On Global FuntouchOS (`IS_VOS == true`), the exact same method returns `true` for every app.
 *
 * Hooks:
 * 1. `android` (`system_server`):
 *    - `com.android.server.notification.VivoPreferencesHelperImpl.supportBadge(String)` -> `true`
 *    - `com.android.server.notification.VivoPreferencesHelperImpl.checkBadgeNotificationPermission(String)` -> `true`
 * 2. `com.vivo.systemuiplugin` (loaded in SystemUI / Settings notification UI):
 *    - `VivoNotificationSettingsBackend.supportBadge(...)` -> `true`
 *    - `VivoNotificationManagerServiceProxy.supportBadge(...)` -> `true`
 *    - `NotificationOpsManagerPlugin.isSupportBadge(...)` -> `true`
 */
object NotificationBadgeUnlockHook {

    private const val TAG = "BadgeUnlock"

    private fun isEnabled(): Boolean = OriginConfigHolder.current().unlockAllAppBadges

    fun hookSystemServer(module: XposedModule, cl: ClassLoader) {
        val cls = runCatching {
            cl.loadClass("com.android.server.notification.VivoPreferencesHelperImpl")
        }.getOrNull() ?: return

        var hooked = 0
        hooked += hookBooleanMethods(module, cls, "supportBadge")
        hooked += hookBooleanMethods(module, cls, "checkBadgeNotificationPermission")

        if (hooked > 0) {
            module.log(
                Log.INFO,
                OriginLiveConfig.TAG,
                "[$TAG] system_server VivoPreferencesHelperImpl hooked ($hooked hooks)",
            )
        }
    }

    fun hookSystemUiPlugin(module: XposedModule, cl: ClassLoader) {
        val targets = listOf(
            "com.vivo.systemuiplugin.systemui.statusbar.notification.VivoNotificationSettingsBackend" to "supportBadge",
            "com.vivo.systemuiplugin.systemui.statusbar.notification.VivoNotificationManagerServiceProxy" to "supportBadge",
            "com.vivo.systemuiplugin.systemui.statusbar.notification.NotificationOpsManagerPlugin" to "isSupportBadge",
            "com.vivo.systemui.statusbar.notification.settings.channels.NotificationBackend" to "isSupportBadge",
        )
        var hooked = 0
        for ((className, methodName) in targets) {
            val cls = runCatching { cl.loadClass(className) }.getOrNull() ?: continue
            hooked += hookBooleanMethods(module, cls, methodName)
        }
        if (hooked > 0) {
            module.log(
                Log.INFO,
                OriginLiveConfig.TAG,
                "[$TAG] SystemUIPlugin badge controllers hooked ($hooked hooks)",
            )
        }
    }

    private fun hookBooleanMethods(
        module: XposedModule,
        cls: Class<*>,
        methodName: String,
    ): Int {
        var count = 0
        for (m in cls.declaredMethods) {
            if (m.name != methodName) continue
            if (m.returnType != Boolean::class.javaPrimitiveType && m.returnType != Boolean::class.javaObjectType) {
                continue
            }
            runCatching {
                module.hook(m)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept { chain ->
                        if (isEnabled()) {
                            return@intercept true
                        }
                        chain.proceed()
                    }
                count++
            }
        }
        return count
    }
}
