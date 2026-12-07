package com.z10cam.hooks.origin.rom

import android.util.Log
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method

/**
 * Verified PD2453 CN OriginOS 6 FCM Delayed-Notification Fix.
 *
 * Bytecode-verified against PD2453 `PowerEffectManager.apk` (`com.vivo.pem`) and `vivo-services.jar` (`android`):
 * 1. `android` (`com.android.server.am.frozen.FrozenConfig`):
 *    - Forces `setFreezeGmsEnabled(false)` so Vivo's QuickFreezer never freezes GMS.
 *    - Forces `isInUnfrozenInitiativeBroadcastList(...)` to return `true` for FCM push broadcasts
 *      (`com.google.android.c2dm.intent.RECEIVE`, `com.google.firebase.MESSAGING_EVENT`, etc.) so
 *      any frozen app immediately thaws and delivers push notifications on time.
 *    - Returns `false` from `allowFreezeWhileGmsAvailable` / `allowFreezeWhileGmsUnavailable` for GMS/FCM packages.
 * 2. `com.vivo.pem` / `com.pemPieProcess`:
 *    - `com.ueppp.misc.gms.ExtraFeaturePlugin`:
 *      - `i(int)` (`AlarmManager.setInterceptGMS`): blocks intercepting GMS heartbeat alarms (forces 0).
 *      - `j(A1.c, boolean)` (`INetworkManagementService.setFirewallUidChainRule`): blocks firewalling GMS UID network.
 *      - `f(Context, int)` & `g(boolean)` (`setCnGmsAppsEnabledSetting`): prevents PEM from disabling CN GMS.
 *      - `onConfigurationChanged(r1.e)`: forces field `f` (`screen_off_disable_gms`) = `false`.
 *    - `com.ueppp.misc.appstate.FreezeApp`:
 *      - `a(A1.c, int, boolean)`: skips `forceFreezePackageAsUser` (`arg2 == true`) for GMS & core push apps.
 *    - `com.ueppp.misc.time.AlarmAlign`:
 *      - `d()`: sets field `c` (`run_gms`) = `true` so GMS heartbeat alarms are not deferred.
 *      - `e(String, String[])`: strips GMS packages from `add_align_package_alarm` / `remove_exemption_package_alarm`.
 */
object FcmPushFixHook {

    private const val TAG = "FcmPushFix"

    private val FCM_BROADCAST_ACTIONS = setOf(
        "com.google.android.c2dm.intent.RECEIVE",
        "com.google.android.c2dm.intent.REGISTRATION",
        "com.google.android.gcm.intent.RETRY",
        "com.google.firebase.MESSAGING_EVENT",
        "com.google.firebase.INSTANCE_ID_EVENT",
    )

    private val GMS_CORE_PACKAGES = setOf(
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.google.android.gsf.login",
        "com.android.vending",
    )

    private val PUSH_EXEMPT_PACKAGES = GMS_CORE_PACKAGES + setOf(
        "com.facebook.orca",
        "com.facebook.katana",
        "com.facebook.mlite",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.thunderdog.challegram",
        "com.zing.zalo",
        "com.discord",
        "com.google.android.gm",
        "com.instagram.android",
        "com.twitter.android",
        "jp.naver.line.android",
        "com.viber.voip",
        "org.thoughtcrime.securesms",
        "com.Slack",
        "com.microsoft.teams",
        "com.microsoft.office.outlook",
        "com.snapchat.android",
        "com.ss.android.ugc.trill",
        "com.zhiliaoapp.musically",
        "com.shopee.vn",
    )

    private fun isEnabled(): Boolean = OriginConfigHolder.current().fcmPushFixEnabled

    fun hookSystemServer(module: XposedModule, cl: ClassLoader) {
        val fcCls = runCatching {
            cl.loadClass("com.android.server.am.frozen.FrozenConfig")
        }.getOrNull() ?: return

        var hookedCount = 0

        // 1. FrozenConfig.setFreezeGmsEnabled(boolean) -> never enable GMS freezing
        findMethodOrNull(fcCls, "setFreezeGmsEnabled", Boolean::class.javaPrimitiveType!!)?.let { m ->
            module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                if (isEnabled() && chain.getArg(0) == true) {
                    return@intercept chain.proceed(arrayOf(false))
                }
                chain.proceed()
            }
            hookedCount++
        }

        // 2. FrozenConfig.isInUnfrozenInitiativeBroadcastList(String, String, String, ProcessRecord)
        // Always thaw target app immediately on FCM push broadcast delivery!
        fcCls.declaredMethods.firstOrNull {
            it.name == "isInUnfrozenInitiativeBroadcastList" && it.parameterTypes.size >= 3 &&
                it.parameterTypes[2] == String::class.java
        }?.let { m ->
            module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                if (isEnabled()) {
                    val action = chain.getArg(2) as? String
                    if (action != null && action in FCM_BROADCAST_ACTIONS) {
                        return@intercept true
                    }
                }
                chain.proceed()
            }
            hookedCount++
        }

        // 3. FrozenConfig.allowFreezeWhileGmsAvailable / allowFreezeWhileGmsUnavailable
        for (methodName in listOf("allowFreezeWhileGmsAvailable", "allowFreezeWhileGmsUnavailable")) {
            findMethodOrNull(fcCls, methodName, String::class.java)?.let { m ->
                module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (isEnabled()) {
                        val pkg = chain.getArg(0) as? String
                        if (pkg != null && pkg in PUSH_EXEMPT_PACKAGES) {
                            return@intercept false
                        }
                    }
                    chain.proceed()
                }
                hookedCount++
            }
        }

        module.log(Log.INFO, OriginLiveConfig.TAG, "[$TAG] system_server FrozenConfig hooked ($hookedCount hooks)")
    }

    fun hookPem(module: XposedModule, cl: ClassLoader) {
        var hookedCount = 0

        // 1. com.ueppp.misc.gms.ExtraFeaturePlugin (CN GMS network firewall, alarm intercept, CN GMS disable)
        runCatching { cl.loadClass("com.ueppp.misc.gms.ExtraFeaturePlugin") }.getOrNull()?.let { efCls ->
            // i(int): calls AlarmManager.setInterceptGMS(int) -> force 0 (never intercept GMS heartbeat)
            findMethodOrNull(efCls, "i", Int::class.javaPrimitiveType!!)?.let { m ->
                module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (isEnabled() && (chain.getArg(0) as? Int ?: 0) != 0) {
                        return@intercept chain.proceed(arrayOf(0))
                    }
                    chain.proceed()
                }
                hookedCount++
            }

            // j(A1.c, boolean): calls INetworkManagementService.setFirewallUidChainRule -> never firewall-block GMS
            efCls.declaredMethods.firstOrNull {
                it.name == "j" && it.parameterTypes.size == 2 && it.parameterTypes[1] == Boolean::class.javaPrimitiveType
            }?.let { m ->
                module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (isEnabled() && chain.getArg(1) == true) {
                        return@intercept null
                    }
                    chain.proceed()
                }
                hookedCount++
            }

            // f(Context, int): calls PackageManager.setCnGmsAppsEnabledSetting -> block state != 1 (disable=3)
            efCls.declaredMethods.firstOrNull {
                it.name == "f" && it.parameterTypes.size == 2 && it.parameterTypes[1] == Int::class.javaPrimitiveType
            }?.let { m ->
                module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (isEnabled()) {
                        val newState = chain.getArg(1) as? Int ?: 1
                        if (newState != 1) {
                            return@intercept false
                        }
                    }
                    chain.proceed()
                }
                hookedCount++
            }

            // g(boolean): execute("set_gms_enable_state") -> ignore disable (false)
            findMethodOrNull(efCls, "g", Boolean::class.javaPrimitiveType!!)?.let { m ->
                module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (isEnabled() && chain.getArg(0) == false) {
                        return@intercept true
                    }
                    chain.proceed()
                }
                hookedCount++
            }

            // onConfigurationChanged(r1.e): keep field `f` (screen_off_disable_gms) = false
            efCls.declaredMethods.firstOrNull {
                it.name == "onConfigurationChanged" && it.parameterTypes.size == 1
            }?.let { m ->
                val screenOffField = runCatching { efCls.getDeclaredField("f").apply { isAccessible = true } }.getOrNull()
                module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val res = chain.proceed()
                    if (isEnabled() && screenOffField != null) {
                        runCatching { screenOffField.setBoolean(chain.thisObject, false) }
                    }
                    res
                }
                hookedCount++
            }
        }

        // 2. com.ueppp.misc.appstate.FreezeApp: never force-freeze GMS or core FCM messaging apps
        runCatching { cl.loadClass("com.ueppp.misc.appstate.FreezeApp") }.getOrNull()?.let { faCls ->
            faCls.declaredMethods.firstOrNull {
                it.name == "a" && it.parameterTypes.size == 3 &&
                    it.parameterTypes[1] == Int::class.javaPrimitiveType &&
                    it.parameterTypes[2] == Boolean::class.javaPrimitiveType
            }?.let { m ->
                module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (isEnabled() && chain.getArg(2) == true) {
                        val appObj = chain.getArg(0)
                        val pkg = extractPackageName(appObj)
                        if (pkg != null && pkg in PUSH_EXEMPT_PACKAGES) {
                            return@intercept 0
                        }
                    }
                    chain.proceed()
                }
                hookedCount++
            }
        }

        // 3. com.ueppp.misc.time.AlarmAlign: keep run_gms = true and keep GMS out of alarm alignment
        runCatching { cl.loadClass("com.ueppp.misc.time.AlarmAlign") }.getOrNull()?.let { aaCls ->
            val runGmsField = runCatching { aaCls.getDeclaredField("c").apply { isAccessible = true } }.getOrNull()
            findMethodOrNull(aaCls, "d")?.let { m ->
                module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (isEnabled() && runGmsField != null) {
                        runCatching { runGmsField.setBoolean(chain.thisObject, true) }
                    }
                    chain.proceed()
                }
                hookedCount++
            }

            findMethodOrNull(aaCls, "e", String::class.java, Array<String>::class.java)?.let { m ->
                module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (isEnabled()) {
                        val ctrlType = chain.getArg(0) as? String
                        val pkgs = chain.getArg(1) as? Array<*>
                        if (pkgs != null && (ctrlType == "add_align_package_alarm" || ctrlType == "remove_exemption_package_alarm")) {
                            val filtered = pkgs.filterIsInstance<String>()
                                .filterNot { it in GMS_CORE_PACKAGES }
                                .toTypedArray()
                            if (filtered.isEmpty()) return@intercept null
                            if (filtered.size != pkgs.size) {
                                return@intercept chain.proceed(arrayOf(ctrlType, filtered))
                            }
                        }
                    }
                    chain.proceed()
                }
                hookedCount++
            }
        }

        module.log(Log.INFO, OriginLiveConfig.TAG, "[$TAG] com.vivo.pem hooked ($hookedCount hooks)")
    }

    private fun extractPackageName(appInfoObj: Any?): String? {
        if (appInfoObj == null) return null
        return runCatching {
            val m = appInfoObj.javaClass.getMethod("packageName")
            m.invoke(appInfoObj) as? String
        }.getOrNull()
    }

    private fun findMethodOrNull(cls: Class<*>, name: String, vararg params: Class<*>): Method? = runCatching {
        cls.getDeclaredMethod(name, *params).apply { isAccessible = true }
    }.getOrNull()
}
