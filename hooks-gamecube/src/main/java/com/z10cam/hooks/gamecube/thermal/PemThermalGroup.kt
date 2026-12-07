package com.z10cam.hooks.gamecube.thermal

import com.z10cam.hooks.gamecube.GameCubeHookGroup
import com.z10cam.hooks.gamecube.GameCubeLiveConfig
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method

/**
 * com.vivo.pem / com.pemPieProcess (OriginOS 6)
 * Implements Tiers 7-12 of the Thermal Control Panel (from GameCube Unlock 0.1.42):
 * - Tier 7: Overheat popup & force-stop block (BroadcastPlugin htp_high, ForceStopUtils high_temp_protect)
 * - Tier 8: Outdoor peak brightness HBM (HbmLimit set_hbm_by_temp_change)
 * - Tier 9: CCC / Safe Mode block (FreezeApp, NetworkState ccc_mode_enter/safe_mode_enter)
 * - Tier 10: Camera & background network speed (CameraPlugin high_temp_scene/flash, NetworkSpeed)
 * - Tier 11: Background CPU/UClamp/Cgroups (OverloadThread, ActiveLoadReductionPlugin, Cgroups *_set blocked, *_clr allowed)
 * - Tier 12: ThermalTypeConfig level mapping (0=ROM Default, 1=Anti-Safe !=10, 2=Perf>=3, 3=Monster>=4, 4=Force5, 5=Force25)
 *
 * SAFETY GUARANTEE: Never touches /vendor/bin/thermal-engine-v2 (115C CPU/GPU, 90C battery),
 * Thermal HAL SHUTDOWN, USB_OVERHEAT_ALARM, or sysfs thermal kernel sensors.
 */
class PemThermalGroup(
    module: XposedModule,
    classLoader: ClassLoader,
    configStore: GameCubeLiveConfig,
) : GameCubeHookGroup("PemThermal", module, classLoader, configStore) {

    private val pluginExecMethods = LinkedHashMap<String, Method>()
    private var cgroupsExecMethod: Method? = null
    private var thermalTypeMethods = ArrayList<Method>()

    override fun preflight(): Boolean {
        val pluginClasses = listOf(
            "BroadcastPlugin" to "com.ueppp.misc.broadcast.BroadcastPlugin",
            "ForceStopUtils" to "com.ueppp.misc.appstate.ForceStopUtils",
            "HbmLimit" to "com.ueppp.misc.sensor.HbmLimit",
            "FreezeApp" to "com.ueppp.misc.appstate.FreezeApp",
            "NetworkState" to "com.ueppp.misc.network.NetworkState",
            "CameraPlugin" to "com.ueppp.camera.camera.CameraPlugin",
            "NetworkSpeed" to "com.ueppp.misc.network.NetworkSpeed",
            "OverloadThread" to "com.ueppp.misc.cpu.OverloadThread",
            "ActiveLoadReductionPlugin" to "com.ueppp.misc.cpu.ActiveLoadReductionPlugin",
        )
        for ((key, fqcn) in pluginClasses) {
            val cls = loadClassOrNull(fqcn) ?: continue
            val m = cls.declaredMethods.firstOrNull { it.name == "execute" }?.apply { isAccessible = true }
            if (m != null) pluginExecMethods[key] = m
        }

        loadClassOrNull("com.ueppp.misc.cpu.Cgroups")?.let { cls ->
            cgroupsExecMethod = cls.declaredMethods.firstOrNull {
                it.name == "executeCgroupAction" || it.name == "execute"
            }?.apply { isAccessible = true }
        }

        loadClassOrNull("com.ueppp.misc.temperature.ThermalTypeConfig")?.let { cls ->
            cls.declaredMethods.forEach { m ->
                if (m.name == "execute" || (m.parameterTypes.size == 1 && m.parameterTypes[0] == Int::class.javaPrimitiveType)) {
                    m.isAccessible = true
                    thermalTypeMethods.add(m)
                }
            }
        }

        return pluginExecMethods.isNotEmpty() || cgroupsExecMethod != null || thermalTypeMethods.isNotEmpty()
    }

    override fun onInstall() {
        pluginExecMethods["BroadcastPlugin"]?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.pemHtpPopupBlock) {
                    val action = extractActionArg(chain.args)
                    if (action in HTP_BROADCAST_ACTIONS) return@hook null
                }
                chain.proceed()
            }
        }

        pluginExecMethods["ForceStopUtils"]?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.pemHtpPopupBlock) {
                    val action = extractActionArg(chain.args)
                    if (action in HTP_FORCESTOP_ACTIONS) return@hook null
                }
                chain.proceed()
            }
        }

        pluginExecMethods["HbmLimit"]?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.pemHbmOutdoor) {
                    val action = extractActionArg(chain.args)
                    if (action == "set_hbm_by_temp_change" || action.contains("hbm", ignoreCase = true)) {
                        return@hook null
                    }
                }
                chain.proceed()
            }
        }

        pluginExecMethods["FreezeApp"]?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.pemCccSafeBlock) {
                    val action = extractActionArg(chain.args)
                    if (action in CCC_SAFE_ACTIONS) return@hook null
                }
                chain.proceed()
            }
        }

        pluginExecMethods["NetworkState"]?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.pemCccSafeBlock) {
                    val action = extractActionArg(chain.args)
                    if (action in CCC_SAFE_ACTIONS) return@hook null
                }
                chain.proceed()
            }
        }

        pluginExecMethods["CameraPlugin"]?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.pemCameraNet) {
                    val action = extractActionArg(chain.args)
                    if (action in CAMERA_TEMP_ACTIONS) return@hook null
                }
                chain.proceed()
            }
        }

        pluginExecMethods["NetworkSpeed"]?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.pemCameraNet) {
                    val action = extractActionArg(chain.args)
                    if (action == "wifi_speed_limit_request" || action.contains("speed_limit")) {
                        return@hook null
                    }
                }
                chain.proceed()
            }
        }

        listOfNotNull(
            pluginExecMethods["OverloadThread"],
            pluginExecMethods["ActiveLoadReductionPlugin"],
        ).forEach { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.pemCpuUclamp) {
                    val action = extractActionArg(chain.args)
                    if (action == "overload_thread_temp_update" || action == "active_load_temp_update") {
                        return@hook null
                    }
                }
                chain.proceed()
            }
        }

        cgroupsExecMethod?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.pemCpuUclamp) {
                    val action = extractActionArg(chain.args)
                    // Block *_set throttling while allowing *_clr cleanup releases
                    if (action.endsWith("_set")) return@hook null
                }
                chain.proceed()
            }
        }

        thermalTypeMethods.forEach { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                val level = if (cfg.masterEnabled) cfg.thermal.thermalTypeLevel else 0
                if (level in 1..5 && chain.args.size == 1 && chain.args[0] is Int) {
                    val raw = chain.args[0] as Int
                    val mapped = remapThermalType(raw, level)
                    if (mapped != raw) {
                        return@hook chain.proceed(arrayOf(mapped))
                    }
                }
                chain.proceed()
            }
        }
    }

    private fun extractActionArg(args: List<Any?>): String {
        for (a in args) {
            if (a is String && a.isNotBlank()) return a
        }
        return ""
    }

    private fun remapThermalType(raw: Int, level: Int): Int = when (level) {
        1 -> if (raw == 10) 3 else raw // Anti-Safe (!= 10)
        2 -> if (raw == 10 || raw == 1) 3 else raw // Perf floor (min 3)
        3 -> if (raw == 10 || raw == 1 || raw == 3) 4 else raw // Monster floor (min 4)
        4 -> 5 // Force Monster+ (5)
        5 -> 25 // Force Benchmark (25)
        else -> raw
    }

    companion object {
        private val HTP_BROADCAST_ACTIONS = setOf(
            "htp_high",
            "htp_nav_notification",
            "send_htp_broadcast",
        )
        private val HTP_FORCESTOP_ACTIONS = setOf(
            "high_temp_protect",
            "force_stop_with_check",
            "high_temp",
        )
        private val CCC_SAFE_ACTIONS = setOf(
            "ccc_mode_enter",
            "safe_mode_enter",
        )
        private val CAMERA_TEMP_ACTIONS = setOf(
            "high_temp_scene",
            "close_torch",
            "front_flash_temp",
            "rear_flash_temp",
            "set_camera_temp_setting",
        )
    }
}
