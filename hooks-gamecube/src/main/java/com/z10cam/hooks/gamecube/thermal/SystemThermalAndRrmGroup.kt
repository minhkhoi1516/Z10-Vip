package com.z10cam.hooks.gamecube.thermal

import com.z10cam.hooks.gamecube.GameCubeHookGroup
import com.z10cam.hooks.gamecube.GameCubeLiveConfig
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * android (system_server) — OriginOS 6 / PD2453 (100% verified against live vivo-services.jar)
 * Implements Group 1 System Thermal Bypass (Tiers 1-4):
 * - Tier 1: RRM thermal refresh-rate suppression (ALL 5 acquireRefreshRate overloads, priority 90050 Thermal votes)
 * - Tier 2: Brightness & HDR when hot (VivoBrightnessPolicyService boolean-safe hooks + skipLimitPercent + VivoLcmSre)
 * - Tier 3: SDR2HDR & MEMC color enhancement under load (DisplayEnhanceController.checkTemperature + VivoDisplayEnhanceManagerService)
 * - Tier 4: Background Job thermal restriction bypass (JobRestrictionController.noteCheckJobThermalRestrictionLocked)
 *
 * Ultra-lightweight: every hook does an O(1) volatile boolean check and returns immediately when OFF.
 */
class SystemThermalAndRrmGroup(
    module: XposedModule,
    classLoader: ClassLoader,
    configStore: GameCubeLiveConfig,
) : GameCubeHookGroup("SystemThermalRrm", module, classLoader, configStore) {

    private val brightnessLimitMethods = ArrayList<Method>()
    private val brightnessSkipMethods = ArrayList<Method>()
    private val brightnessHotMethods = ArrayList<Method>()
    private val hbmThermalMethods = ArrayList<Method>()
    private val displayEnhanceHotMethods = ArrayList<Method>()
    private val jobRestrictVoidMethods = ArrayList<Method>()
    private val jobRestrictBoolMethods = ArrayList<Method>()
    private val rrmAcquireMethods = ArrayList<Method>()

    override fun preflight(): Boolean {
        // Tier 2: Brightness & HDR thermal policy (PD2453 VivoBrightnessPolicyService returns boolean!)
        val briPolicyNames = listOf(
            "com.android.server.display.brightness.brightnesspolicy.VivoBrightnessPolicyService",
            "com.android.server.display.brightness.VivoBrightnessPolicyService",
            "com.android.server.display.brightness.policy.VivoBrightnessPolicyService",
            "com.android.server.display.brightness.VivoBrightnessTemperaturePolicy",
            "com.android.server.display.brightness.thermal.VivoBrightnessTemperaturePolicy",
            "com.android.server.display.brightness.VivoLcmBrightnessController",
        )
        for (fqcn in briPolicyNames) {
            val cls = loadClassOrNull(fqcn) ?: continue
            cls.declaredMethods.forEach { m ->
                if (Modifier.isAbstract(m.modifiers)) return@forEach
                when (m.name) {
                    "setBrightnessPolicyLimitPercent",
                    "setBrightnessPolicyLimitPercentV2",
                    "setBrightnessPolicyLimitV3",
                    "updateTemperaturePolicyMaxNit" -> {
                        m.isAccessible = true
                        brightnessLimitMethods.add(m)
                    }
                    "skipLimitPercent" -> {
                        if (m.returnType == Boolean::class.javaPrimitiveType) {
                            m.isAccessible = true
                            brightnessSkipMethods.add(m)
                        }
                    }
                    "isTemperatureLimitHdrEnable",
                    "checkIsHighTemperature" -> {
                        if (m.returnType == Boolean::class.javaPrimitiveType) {
                            m.isAccessible = true
                            brightnessHotMethods.add(m)
                        }
                    }
                }
            }
        }

        // Tier 2 / Tier 8 companion: VivoLcmSre HBM & thermal check
        loadClassOrNull("com.android.server.display.brightness.sre.VivoLcmSre")?.let { cls ->
            cls.declaredMethods.forEach { m ->
                if (Modifier.isAbstract(m.modifiers)) return@forEach
                if ((m.name == "isMaxHbmLimitActivated" ||
                        m.name == "checkIsHighTemperature" ||
                        m.name == "needCheckTemperature") &&
                    m.returnType == Boolean::class.javaPrimitiveType
                ) {
                    m.isAccessible = true
                    hbmThermalMethods.add(m)
                }
            }
        }

        // Tier 3: SDR2HDR & MEMC display enhance thermal cutoff (PD2453 concrete methods)
        loadClassOrNull("com.android.server.display.color.displayenhance.DisplayEnhanceController")?.let { cls ->
            cls.declaredMethods.forEach { m ->
                if (!Modifier.isAbstract(m.modifiers) &&
                    m.name == "checkTemperature" &&
                    m.returnType == Boolean::class.javaPrimitiveType
                ) {
                    m.isAccessible = true
                    displayEnhanceHotMethods.add(m)
                }
            }
        }
        loadClassOrNull("com.android.server.display.color.displayenhance.VivoDisplayEnhanceManagerService")?.let { cls ->
            cls.declaredMethods.forEach { m ->
                if (!Modifier.isAbstract(m.modifiers) &&
                    (m.name == "hasHighTemp" || m.name == "needCheckTemperature" || m.name == "checkIsHighTemperature") &&
                    m.returnType == Boolean::class.javaPrimitiveType
                ) {
                    m.isAccessible = true
                    displayEnhanceHotMethods.add(m)
                }
            }
        }

        // Tier 4: Background Job thermal restriction (PD2453 uses noteCheckJobThermalRestrictionLocked)
        loadClassOrNull("com.vivo.server.pem.usage.job.JobRestrictionController")?.let { cls ->
            cls.declaredMethods.forEach { m ->
                if (Modifier.isAbstract(m.modifiers)) return@forEach
                if (m.name == "noteCheckJobThermalRestrictionLocked" &&
                    m.returnType == Void.TYPE
                ) {
                    m.isAccessible = true
                    jobRestrictVoidMethods.add(m)
                } else if ((m.name == "isJobRestricted" || m.name == "isRestricted") &&
                    m.returnType == Boolean::class.javaPrimitiveType
                ) {
                    m.isAccessible = true
                    jobRestrictBoolMethods.add(m)
                }
            }
        }

        // Tier 1: RRM RefreshRateAdjuster thermal vote suppression — hook ALL 5 overloads returning Long!
        listOf(
            "com.vivo.services.rrm.RefreshRateAdjuster",
            "com.vivo.services.rms.display.RefreshRateAdjuster",
        ).forEach { fqcn ->
            val cls = loadClassOrNull(fqcn) ?: return@forEach
            cls.declaredMethods.forEach { m ->
                if (!Modifier.isAbstract(m.modifiers) &&
                    m.name == "acquireRefreshRate" &&
                    m.returnType == Long::class.javaPrimitiveType
                ) {
                    m.isAccessible = true
                    rrmAcquireMethods.add(m)
                }
            }
        }

        return brightnessLimitMethods.isNotEmpty() ||
            brightnessSkipMethods.isNotEmpty() ||
            brightnessHotMethods.isNotEmpty() ||
            hbmThermalMethods.isNotEmpty() ||
            displayEnhanceHotMethods.isNotEmpty() ||
            jobRestrictVoidMethods.isNotEmpty() ||
            jobRestrictBoolMethods.isNotEmpty() ||
            rrmAcquireMethods.isNotEmpty()
    }

    override fun onInstall() {
        brightnessLimitMethods.forEach { m ->
            val returnsBool = m.returnType == Boolean::class.javaPrimitiveType
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.sysBrightnessHdr) {
                    return@hook if (returnsBool) false else null
                }
                chain.proceed()
            }
        }
        brightnessSkipMethods.forEach { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.sysBrightnessHdr) return@hook true
                chain.proceed()
            }
        }
        brightnessHotMethods.forEach { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.sysBrightnessHdr) return@hook false
                chain.proceed()
            }
        }
        hbmThermalMethods.forEach { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && (cfg.thermal.pemHbmOutdoor || cfg.thermal.sysBrightnessHdr)) {
                    return@hook false
                }
                chain.proceed()
            }
        }
        displayEnhanceHotMethods.forEach { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.sysSdr2Hdr) return@hook false
                chain.proceed()
            }
        }
        jobRestrictVoidMethods.forEach { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.sysBgJob) return@hook null
                chain.proceed()
            }
        }
        jobRestrictBoolMethods.forEach { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.sysBgJob) return@hook false
                chain.proceed()
            }
        }
        rrmAcquireMethods.forEach { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.thermal.sysRrmThermal) {
                    // Suppress Vivo Thermal scene vote (priority 90050 / scene name containing "Thermal")
                    val args = chain.args
                    val isThermalScene = args.any { arg ->
                        (arg is String && arg.contains("Thermal", ignoreCase = true)) ||
                            (arg is Int && arg in 90045..90060)
                    }
                    if (isThermalScene) return@hook -1L
                }
                chain.proceed()
            }
        }
    }
}
