package com.z10cam.hooks.gamecube.gamecube

import com.z10cam.core.model.GameAppRule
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
 * Hardware Q1 Frame Interpolation (type=258, up to 144 FPS) via in-RAM donor entity cloning
 * with universal gameIndex=10000 + GameCube FI thermal guard.
 */
class Q1FrameInterGroup(
    module: XposedModule,
    classLoader: ClassLoader,
    configStore: GameCubeLiveConfig,
) : GameCubeHookGroup("Q1FrameInter", module, classLoader, configStore) {

    private var fieldFiList: Field? = null
    private var methodInitFiList: Method? = null
    private var entityCtor: Constructor<*>? = null
    private var entityGetPkg: Method? = null
    private var entityGetIndex: Method? = null
    private var entityGetTipMap: Method? = null
    private var valueItemCtor: Constructor<*>? = null
    private var strategyDataFind: Method? = null
    private var managerGetInstance: Method? = null
    private var managerGetCurrentPkg: Method? = null
    private var fiIsOverheat: Method? = null
    private var fiPeriodicThermalCheck: Method? = null
    private var fiOverheatCallback: Method? = null

    private val syntheticCache = ConcurrentHashMap<String, Any>()
    @Volatile
    private var originalSnapshot: List<Any> = emptyList()

    override fun preflight(): Boolean {
        val serviceCls = loadClassOrNull("com.vivo.gameassistant.AssistantUIService") ?: return false
        fieldFiList = findFieldOrNull(serviceCls, "h") ?: return false
        methodInitFiList = findMethodOrNull(serviceCls, "j") ?: return false

        val entCls = loadClassOrNull("com.vivo.common.frameintersupportlist.entity.a") ?: return false
        entityCtor = findConstructorOrNull(
            entCls,
            String::class.java,
            String::class.java,
            String::class.java,
            Int::class.javaPrimitiveType!!,
            Boolean::class.javaPrimitiveType!!,
            List::class.java,
            List::class.java,
            Map::class.java,
            Double::class.javaPrimitiveType!!,
            Double::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
        ) ?: return false
        entityGetPkg = findMethodOrNull(entCls, "k") ?: return false
        entityGetIndex = findMethodOrNull(entCls, "f") ?: return false
        entityGetTipMap = findMethodOrNull(entCls, "d") ?: return false

        val itemCls = loadClassOrNull("e7.b") ?: return false
        valueItemCtor = findConstructorOrNull(
            itemCls,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
        ) ?: return false

        val e9jCls = loadClassOrNull("e9.j") ?: return false
        strategyDataFind = findMethodOrNull(e9jCls, "s", String::class.java) ?: return false

        val mgrCls = loadClassOrNull("com.vivo.gameassistant.p") ?: return false
        managerGetInstance = findMethodOrNull(mgrCls, "V") ?: return false
        managerGetCurrentPkg = findMethodOrNull(mgrCls, "O0") ?: return false

        val fiCtrlCls = loadClassOrNull("com.vivo.gameassistant.frameinterpolation.h") ?: return false
        fiIsOverheat = findMethodOrNull(fiCtrlCls, "G0", Double::class.javaPrimitiveType!!) ?: return false
        fiPeriodicThermalCheck = findMethodOrNull(fiCtrlCls, "K0", Long::class.javaObjectType) ?: return false
        fiOverheatCallback = findMethodOrNull(fiCtrlCls, "j0", Int::class.javaPrimitiveType!!) ?: return false
        return true
    }

    override fun onInstall() {
        hook(methodInitFiList!!) { chain ->
            val res = chain.proceed()
            captureOriginalAndSync()
            res
        }

        hook(strategyDataFind!!) { chain ->
            val cfg = configStore.current()
            if (!cfg.masterEnabled) return@hook chain.proceed()
            val argPkg = chain.getArg(0) as? String
            val pkg = if (argPkg.isNullOrEmpty()) currentForegroundPkg() else argPkg
            if (!pkg.isNullOrEmpty()) {
                val rule = cfg.rules[pkg]
                if (rule != null && rule.frameInterEnabled) {
                    return@hook buildEntityForRule(rule)
                }
            }
            chain.proceed()
        }

        hook(fiIsOverheat!!) { chain ->
            if (shouldBypassCurrentGameThermal()) return@hook false
            chain.proceed()
        }
        hook(fiPeriodicThermalCheck!!) { chain ->
            if (shouldBypassCurrentGameThermal()) return@hook null
            chain.proceed()
        }
        hook(fiOverheatCallback!!) { chain ->
            if (shouldBypassCurrentGameThermal()) return@hook null
            chain.proceed()
        }

        configStore.addChangeListener {
            syntheticCache.clear()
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
        return rule.bypassThermal && (rule.frameInterEnabled || rule.srMode.stateValue > 0)
    }

    private fun captureOriginalAndSync() {
        runCatching {
            val current = fieldFiList?.get(null) as? List<*>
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
                (fieldFiList?.get(null) as? List<*>)?.filterNotNull().orEmpty()
            }
            val activeRules = if (cfg.masterEnabled) cfg.rules.values.filter { it.frameInterEnabled } else emptyList()
            if (activeRules.isEmpty()) {
                if (originalSnapshot.isNotEmpty()) {
                    fieldFiList?.set(null, CopyOnWriteArrayList(originalSnapshot))
                }
                return
            }
            val overridePkgs = activeRules.map { it.packageName }.toHashSet()
            val merged = CopyOnWriteArrayList<Any>()
            for (item in base) {
                val pkg = entityGetPkg?.invoke(item) as? String
                if (pkg == null || pkg !in overridePkgs) merged.add(item)
            }
            for (rule in activeRules) {
                merged.add(buildEntityForRule(rule))
            }
            fieldFiList?.set(null, merged)
        }.onFailure { logWarn("syncCacheList failed", it) }
    }

    private fun findDonorTipMap(): Map<*, *> {
        for (item in originalSnapshot) {
            runCatching {
                val idx = entityGetIndex?.invoke(item) as? Int
                if (idx == GameCubeBaselineGuard.UNIVERSAL_Q1_GAME_INDEX) {
                    val tip = entityGetTipMap?.invoke(item) as? Map<*, *>
                    if (!tip.isNullOrEmpty()) return tip
                }
            }
        }
        return emptyMap<Any, Any>()
    }

    private fun buildEntityForRule(rule: GameAppRule): Any {
        val key = "${rule.packageName}|${rule.effectiveGameFps}|${rule.effectiveDepressFps}|${rule.effectiveTargetFps}"
        syntheticCache[key]?.let { return it }
        val boostItem = valueItemCtor!!.newInstance(
            rule.effectiveGameFps,
            rule.effectiveDepressFps,
            rule.effectiveTargetFps,
        )
        val entity = entityCtor!!.newInstance(
            rule.packageName,
            rule.packageName,
            "#",
            GameCubeBaselineGuard.UNIVERSAL_Q1_GAME_INDEX,
            false,
            listOf(boostItem),
            emptyList<Any>(),
            findDonorTipMap(),
            46.0,
            42.0,
            0,
            1,
        )
        syntheticCache[key] = entity
        return entity
    }
}
