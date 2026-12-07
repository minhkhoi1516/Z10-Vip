package com.z10cam.hooks.gamecube.gamecube

import android.view.View
import android.widget.RadioButton
import com.z10cam.hooks.gamecube.GameCubeHookGroup
import com.z10cam.hooks.gamecube.GameCubeLiveConfig
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * com.vivo.gamecube:assistantui (14.0.13.02_de)
 * Combined Monster+ (no cooler required), VisualEnhance/Nova 3.0 GameFilter 144FPS unlock,
 * Force FPS Counter, and Hide Game Center tab hooks.
 */
class MonsterVisualPolishGroup(
    module: XposedModule,
    classLoader: ClassLoader,
    configStore: GameCubeLiveConfig,
) : GameCubeHookGroup("MonsterVisualPolish", module, classLoader, configStore) {

    private var methodIsBackClipConnected: Method? = null
    private var deIsOverheat: Method? = null
    private var gfIsOverheat: Method? = null
    private var gfOnTemp: Method? = null
    private var gfHighFpsLimit: Method? = null
    private var dockOnAttached: Method? = null
    private var dockOnUnionState: Method? = null
    private var fieldGameCenterBtn: Field? = null
    private var fieldSwitchBtn: Field? = null
    private var fieldDockClickState: Field? = null
    private var stateSwitchView: Any? = null
    private var managerGetInstance: Method? = null
    private var managerGetCurrentPkg: Method? = null

    override fun preflight(): Boolean {
        val mgrCls = loadClassOrNull("com.vivo.gameassistant.p")
        if (mgrCls != null) {
            managerGetInstance = findMethodOrNull(mgrCls, "V")
            managerGetCurrentPkg = findMethodOrNull(mgrCls, "O0")
        }

        methodIsBackClipConnected = loadClassOrNull("com.vivo.gameassistant.homegui.sideslide.panels.performance.modeshift.a")
            ?.let { findMethodOrNull(it, "a") }

        deIsOverheat = loadClassOrNull("com.vivo.gameassistant.displayenhance.c")
            ?.let { findMethodOrNull(it, "a0", Int::class.javaPrimitiveType!!) }

        val gfCls = loadClassOrNull("com.vivo.gameassistant.gamefilter.a")
        if (gfCls != null) {
            gfIsOverheat = findMethodOrNull(gfCls, "g0")
            gfOnTemp = findMethodOrNull(gfCls, "p", Double::class.javaPrimitiveType!!, Double::class.javaPrimitiveType!!)
            gfHighFpsLimit = findMethodOrNull(gfCls, "d0", String::class.java)
        }

        val dockCls = loadClassOrNull("com.vivo.gameassistant.homegui.sideslide.dock.view.EdgeDockView")
        val baseDockCls = loadClassOrNull("com.vivo.gameassistant.gametheme.BaseEdgeDockView")
        val unionEventCls = loadClassOrNull("ka.d")
        if (dockCls != null && baseDockCls != null) {
            dockOnAttached = findMethodOrNull(dockCls, "onAttachedToWindow")
            dockOnUnionState = unionEventCls?.let { findMethodOrNull(dockCls, "onUnionStateEvent", it) }
            fieldGameCenterBtn = findFieldOrNull(baseDockCls, "d")
            fieldSwitchBtn = findFieldOrNull(baseDockCls, "b")
            fieldDockClickState = findFieldOrNull(dockCls, "w")
            val enumCls = loadClassOrNull("com.vivo.gameassistant.homegui.sideslide.dock.view.EdgeDockView\$DockClickState")
            stateSwitchView = enumCls?.enumConstants?.firstOrNull { (it as? Enum<*>)?.name == "STATE_SWITCH_VIEW" }
        }

        return methodIsBackClipConnected != null || gfHighFpsLimit != null || dockOnAttached != null
    }

    override fun onInstall() {
        methodIsBackClipConnected?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled) {
                    val pkg = currentForegroundPkg()
                    if (!pkg.isNullOrEmpty() && cfg.rules[pkg]?.monsterPlusNoCooler == true) {
                        return@hook true
                    }
                }
                chain.proceed()
            }
        }

        deIsOverheat?.let { m ->
            hook(m) { chain ->
                if (shouldBypassThermal()) return@hook false
                chain.proceed()
            }
        }
        gfIsOverheat?.let { m ->
            hook(m) { chain ->
                if (shouldBypassThermal()) return@hook false
                chain.proceed()
            }
        }
        gfOnTemp?.let { m ->
            hook(m) { chain ->
                if (shouldBypassThermal()) return@hook null
                chain.proceed()
            }
        }
        gfHighFpsLimit?.let { m ->
            hook(m) { chain ->
                val cfg = configStore.current()
                if (cfg.masterEnabled) {
                    val pkg = (chain.getArg(0) as? String)?.takeIf { it.isNotEmpty() } ?: currentForegroundPkg()
                    if (!pkg.isNullOrEmpty() && (cfg.rules[pkg]?.unlockVisualEnhance == true || cfg.unlockNightVision)) {
                        return@hook false
                    }
                }
                chain.proceed()
            }
        }

        if (dockOnAttached != null && fieldGameCenterBtn != null) {
            hook(dockOnAttached!!) { chain ->
                val res = chain.proceed()
                val cfg = configStore.current()
                if (cfg.masterEnabled && cfg.hideGameCenter) hideGameCenterTab(chain.thisObject)
                res
            }
            dockOnUnionState?.let { unionMethod ->
                hook(unionMethod) { chain ->
                    val cfg = configStore.current()
                    if (cfg.masterEnabled && cfg.hideGameCenter) {
                        hideGameCenterTab(chain.thisObject)
                        return@hook null
                    }
                    chain.proceed()
                }
            }
        }
    }

    private fun hideGameCenterTab(dockObj: Any?) {
        if (dockObj == null) return
        runCatching {
            (fieldGameCenterBtn?.get(dockObj) as? View)?.visibility = View.GONE
            val currentState = fieldDockClickState?.get(dockObj) as? Enum<*>
            if (currentState?.name == "STATE_GAME_CENTER" && stateSwitchView != null) {
                fieldDockClickState?.set(dockObj, stateSwitchView)
                (fieldSwitchBtn?.get(dockObj) as? RadioButton)?.isChecked = true
            }
        }
    }

    private fun currentForegroundPkg(): String? = runCatching {
        val mgr = managerGetInstance?.invoke(null) ?: return null
        managerGetCurrentPkg?.invoke(mgr) as? String
    }.getOrNull()

    private fun shouldBypassThermal(): Boolean {
        val cfg = configStore.current()
        if (!cfg.masterEnabled) return false
        if (cfg.thermal.gcGwGlobalBypass) return true
        val pkg = currentForegroundPkg() ?: return false
        return cfg.rules[pkg]?.bypassThermal == true
    }
}
