package com.z10cam.hooks.gamecube.gamewatch

import android.app.ActivityManager
import android.content.Context
import com.z10cam.hooks.gamecube.GameCubeHookGroup
import com.z10cam.hooks.gamecube.GameCubeLiveConfig
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * com.vivo.gamewatch (25.0.0.06)
 * Unified GameWatch hooks:
 * 1. Q1 MEMC thermal step-down bypass (j0.l.v0)
 * 2. Thermal FPS cap bypass (m0.f.k)
 * 3. SuperTouch / VsyncImd whitelist (e0.f0.v / e0.f0.A) & isGameApp (k.d.L)
 */
class GameWatchUnifiedGroup(
    module: XposedModule,
    classLoader: ClassLoader,
    configStore: GameCubeLiveConfig,
    private val context: Context,
) : GameCubeHookGroup("GameWatchUnified", module, classLoader, configStore) {

    private var methodThermalStepDown: Method? = null
    private var fieldOverheatFlag: Field? = null
    private var fieldCurrentPkg: Field? = null
    private var fieldActiveConfig: Field? = null
    private var fieldBaseConfig: Field? = null
    private var fieldConfigPid: Field? = null

    private var methodAcquireThermalLimit: Method? = null
    private var fieldArgPkg: Field? = null

    private var methodWhitelistCheck: Method? = null
    private var methodVsyncImdValid: Method? = null
    private var methodIsGameApp: Method? = null

    @Volatile
    private var lastPid: Int = -1
    @Volatile
    private var lastPidPkg: String? = null

    override fun preflight(): Boolean {
        val adjusterCls = loadClassOrNull("j0.l")
        if (adjusterCls != null) {
            methodThermalStepDown = findMethodOrNull(
                adjusterCls,
                "v0",
                Double::class.javaPrimitiveType!!,
                Boolean::class.javaPrimitiveType!!,
            )?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
            fieldOverheatFlag = findFieldOrNull(adjusterCls, "s")
            fieldCurrentPkg = findFieldOrNull(adjusterCls, "q")
            fieldActiveConfig = findFieldOrNull(adjusterCls, "x")
            fieldBaseConfig = findFieldOrNull(adjusterCls, "z")
            fieldConfigPid = loadClassOrNull("j0.l\$c")?.let { findFieldOrNull(it, "c") }
        }

        val fpsCls = loadClassOrNull("m0.f")
        val fpsArgCls = loadClassOrNull("m0.f\$a")
        if (fpsCls != null && fpsArgCls != null) {
            methodAcquireThermalLimit = findMethodOrNull(fpsCls, "k", fpsArgCls)
                ?.takeIf { it.returnType == Long::class.javaPrimitiveType }
            fieldArgPkg = findFieldOrNull(fpsArgCls, "a")?.takeIf { it.type == String::class.java }
        }

        val vsyncCls = loadClassOrNull("e0.f0")
        if (vsyncCls != null) {
            methodWhitelistCheck = findMethodOrNull(vsyncCls, "v", String::class.java)
            methodVsyncImdValid = findMethodOrNull(vsyncCls, "A", String::class.java)
        }
        methodIsGameApp = loadClassOrNull("k.d")?.let { findMethodOrNull(it, "L", String::class.java) }

        return methodThermalStepDown != null || methodAcquireThermalLimit != null || methodWhitelistCheck != null
    }

    override fun onInstall() {
        methodThermalStepDown?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (!cfg.masterEnabled) return@hook chain.proceed()
                val instance = chain.thisObject ?: return@hook chain.proceed()
                val pkg = resolveTargetPackage(instance)
                val shouldBypass = cfg.thermal.gcGwGlobalBypass ||
                    (!pkg.isNullOrEmpty() && cfg.rules[pkg]?.let { it.bypassThermal && (it.frameInterEnabled || it.srMode.stateValue > 0) } == true)
                if (shouldBypass) {
                    runCatching { fieldOverheatFlag?.setBoolean(instance, false) }
                    return@hook false
                }
                chain.proceed()
            }
        }

        methodAcquireThermalLimit?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled) {
                    val pkg = runCatching { chain.getArg(0)?.let { fieldArgPkg?.get(it) as? String } }.getOrNull()
                    if (cfg.thermal.gcGwGlobalBypass || (!pkg.isNullOrEmpty() && cfg.rules[pkg]?.bypassThermal == true)) {
                        return@hook -1L
                    }
                }
                chain.proceed()
            }
        }

        methodWhitelistCheck?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                val pkg = chain.getArg(0) as? String
                if (cfg.masterEnabled && !pkg.isNullOrEmpty() && cfg.rules[pkg]?.unlockSuperTouch == true) {
                    return@hook true
                }
                chain.proceed()
            }
        }

        methodVsyncImdValid?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                val pkg = chain.getArg(0) as? String
                if (cfg.masterEnabled && !pkg.isNullOrEmpty() && cfg.rules[pkg]?.unlockSuperTouch == true) {
                    return@hook true
                }
                chain.proceed()
            }
        }

        methodIsGameApp?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                val pkg = chain.getArg(0) as? String
                if (cfg.masterEnabled && !pkg.isNullOrEmpty() && cfg.rules[pkg]?.isAnyFeatureActive == true) {
                    return@hook true
                }
                chain.proceed()
            }
        }
    }

    private fun resolveTargetPackage(adjuster: Any): String? {
        val direct = runCatching { (fieldCurrentPkg?.get(adjuster) as? String)?.takeIf { it.isNotBlank() } }.getOrNull()
        if (direct != null) return direct
        val pid = extractPid(runCatching { fieldActiveConfig?.get(adjuster) }.getOrNull())
            .takeIf { it > 0 }
            ?: extractPid(runCatching { fieldBaseConfig?.get(adjuster) }.getOrNull())
        if (pid <= 0) return null
        if (pid == lastPid && !lastPidPkg.isNullOrEmpty()) return lastPidPkg
        val resolved = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
            val proc = am.runningAppProcesses?.firstOrNull { it.pid == pid }
            proc?.pkgList?.firstOrNull() ?: proc?.processName?.substringBefore(':')
        }.getOrNull()
        if (!resolved.isNullOrEmpty()) {
            lastPid = pid
            lastPidPkg = resolved
        }
        return resolved
    }

    private fun extractPid(configObj: Any?): Int =
        if (configObj == null) -1 else runCatching { fieldConfigPid?.getInt(configObj) ?: -1 }.getOrDefault(-1)
}
