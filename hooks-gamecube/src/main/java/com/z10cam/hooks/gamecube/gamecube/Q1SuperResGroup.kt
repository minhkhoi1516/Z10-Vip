package com.z10cam.hooks.gamecube.gamecube

import android.content.Context
import com.z10cam.core.model.GameAppRule
import com.z10cam.core.model.SrMode
import com.z10cam.hooks.gamecube.GameCubeBaselineGuard
import com.z10cam.hooks.gamecube.GameCubeHookGroup
import com.z10cam.hooks.gamecube.GameCubeLiveConfig
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * com.vivo.gamecube:assistantui (14.0.13.02_de)
 * Hardware Q1 Super Resolution (type=9 LDSR + 1.5K Ultra state=2 + Concurrent MEMC 36->72 FPS)
 * + SR thermal bypass.
 */
class Q1SuperResGroup(
    module: XposedModule,
    classLoader: ClassLoader,
    configStore: GameCubeLiveConfig,
) : GameCubeHookGroup("Q1SuperRes", module, classLoader, configStore) {

    private var fieldSrList: Field? = null
    private var methodInitSrList: Method? = null
    private var srEntityCtor: Constructor<*>? = null
    private var srEntityGetPkg: Method? = null
    private var srHandGameForeOrBack: Method? = null
    private var srIsOverheat: Method? = null
    private var srOnTempChanged: Method? = null
    private var commonIsExtremeSrV1: Method? = null
    private var managerGetInstance: Method? = null
    private var managerGetCurrentPkg: Method? = null

    private val syntheticCache = ConcurrentHashMap<String, Any>()
    @Volatile
    private var originalSnapshot: List<Any> = emptyList()
    @Volatile
    private var listDirty = true
    @Volatile
    private var lastInjectedList: Any? = null

    override fun preflight(): Boolean {
        val srCacheCls = loadClassOrNull("a8.f") ?: return false
        fieldSrList = findFieldOrNull(srCacheCls, "a") ?: return false
        methodInitSrList = findMethodOrNull(srCacheCls, "c", Context::class.java) ?: return false

        val entityCls = loadClassOrNull("a8.e") ?: return false
        srEntityCtor = findConstructorOrNull(
            entityCls,
            String::class.java,
            String::class.java,
            String::class.java,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Double::class.javaPrimitiveType!!,
            Double::class.javaPrimitiveType!!,
            Double::class.javaPrimitiveType!!,
            Double::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            String::class.java,
        ) ?: return false
        srEntityGetPkg = findMethodOrNull(entityCls, "p") ?: return false

        val srCtrlCls = loadClassOrNull("com.vivo.gameassistant.superresolution.j") ?: return false
        srHandGameForeOrBack = findMethodOrNull(
            srCtrlCls,
            "V0",
            String::class.java,
            Boolean::class.javaPrimitiveType!!,
        ) ?: return false
        srIsOverheat = findMethodOrNull(srCtrlCls, "l1", Int::class.javaPrimitiveType!!) ?: return false
        srOnTempChanged = findMethodOrNull(
            srCtrlCls,
            "p",
            Double::class.javaPrimitiveType!!,
            Double::class.javaPrimitiveType!!,
        ) ?: return false

        commonIsExtremeSrV1 = loadClassOrNull("com.vivo.common.a")?.let { findMethodOrNull(it, "z0") } ?: return false

        val mgrCls = loadClassOrNull("com.vivo.gameassistant.p") ?: return false
        managerGetInstance = findMethodOrNull(mgrCls, "V") ?: return false
        managerGetCurrentPkg = findMethodOrNull(mgrCls, "O0") ?: return false
        return true
    }

    override fun onInstall() {
        hook(methodInitSrList!!) { chain ->
            val res = chain.proceed()
            listDirty = true
            captureOriginalAndSync()
            res
        }

        hook(srHandGameForeOrBack!!) { chain ->
            val cur = runCatching { fieldSrList?.get(null) }.getOrNull()
            if (listDirty || (lastInjectedList != null && cur !== lastInjectedList)) {
                captureOriginalAndSync()
            }
            chain.proceed()
        }

        hook(commonIsExtremeSrV1!!) { chain ->
            val cfg = configStore.current()
            if (cfg.masterEnabled) {
                val pkg = currentForegroundPkg()
                if (!pkg.isNullOrEmpty() && cfg.rules[pkg]?.srMode == SrMode.ULTRA_15K) {
                    return@hook true
                }
            }
            chain.proceed()
        }

        hook(srIsOverheat!!) { chain ->
            if (shouldBypassCurrentGameThermal()) return@hook false
            chain.proceed()
        }
        hook(srOnTempChanged!!) { chain ->
            if (shouldBypassCurrentGameThermal()) return@hook null
            chain.proceed()
        }

        configStore.addChangeListener {
            syntheticCache.clear()
            listDirty = true
            syncCacheList()
        }
        captureOriginalAndSync()
    }

    private fun currentForegroundPkg(): String? = runCatching {
        val mgr = managerGetInstance?.invoke(null) ?: return null
        managerGetCurrentPkg?.invoke(mgr) as? String
    }.getOrNull()

    private fun shouldBypassCurrentGameThermal(): Boolean {
        val cfg = configStore.current()
        if (!cfg.masterEnabled) return false
        if (cfg.thermal.gcGwGlobalBypass) return true
        val pkg = currentForegroundPkg() ?: return false
        val rule = cfg.rules[pkg] ?: return false
        return rule.bypassThermal && rule.srMode != SrMode.OFF
    }

    private fun captureOriginalAndSync() {
        runCatching {
            val current = fieldSrList?.get(null) as? List<*>
            if (!current.isNullOrEmpty() && originalSnapshot.isEmpty()) {
                originalSnapshot = current.filterNotNull().toList()
            }
        }
        syncCacheList()
    }

    private fun syncCacheList() {
        runCatching {
            val cfg = configStore.current()
            val base = if (originalSnapshot.isNotEmpty()) {
                originalSnapshot
            } else {
                (fieldSrList?.get(null) as? List<*>)?.filterNotNull().orEmpty()
            }
            val activeRules = if (cfg.masterEnabled) cfg.rules.values.filter { it.srMode != SrMode.OFF } else emptyList()
            if (activeRules.isEmpty()) {
                if (originalSnapshot.isNotEmpty()) {
                    val restored = CopyOnWriteArrayList(originalSnapshot)
                    fieldSrList?.set(null, restored)
                    lastInjectedList = restored
                }
                listDirty = false
                return
            }
            val overridePkgs = activeRules.map { it.packageName }.toHashSet()
            val merged = CopyOnWriteArrayList<Any>()
            for (item in base) {
                val pkg = srEntityGetPkg?.invoke(item) as? String
                if (pkg == null || pkg !in overridePkgs) merged.add(item)
            }
            for (rule in activeRules) {
                merged.add(buildEntityForRule(rule))
            }
            fieldSrList?.set(null, merged)
            lastInjectedList = merged
            listDirty = false
        }.onFailure { logWarn("syncCacheList failed", it) }
    }

    private fun buildEntityForRule(rule: GameAppRule): Any {
        val key = "${rule.packageName}|${rule.srMode.id}|${rule.srConcurrentMemc}"
        syntheticCache[key]?.let { return it }
        val isUltra = rule.srMode == SrMode.ULTRA_15K
        val frameDepress = if (isUltra && rule.srConcurrentMemc) 36 else 0
        val frameInter = if (isUltra && rule.srConcurrentMemc) 72 else 0
        val ultraLabel = if (isUltra) "1.5K" else ""
        val entity = srEntityCtor!!.newInstance(
            rule.packageName,
            rule.packageName,
            "#",
            rule.srMode.stateValue,
            frameDepress,
            frameInter,
            0,
            0,
            48.0,
            45.0,
            47.0,
            44.0,
            GameCubeBaselineGuard.UNIVERSAL_Q1_GAME_INDEX,
            0,
            0,
            0,
            ultraLabel,
        )
        syntheticCache[key] = entity
        return entity
    }
}
