package com.z10cam.hooks.gamecube.gamecube

import com.z10cam.hooks.gamecube.GameCubeHookGroup
import com.z10cam.hooks.gamecube.GameCubeLiveConfig
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method

/**
 * com.vivo.gamecube:daemon (14.0.13.02_de)
 * Enrolls user-selected apps into GameCube's in-RAM mAddedList (com.vivo.gamedaemon.i0.A()).
 */
class DaemonEnrollGroup(
    module: XposedModule,
    classLoader: ClassLoader,
    configStore: GameCubeLiveConfig,
) : GameCubeHookGroup("DaemonEnroll", module, classLoader, configStore) {

    private var methodGetAddedList: Method? = null

    override fun preflight(): Boolean {
        val daemonDataMgr = loadClassOrNull("com.vivo.gamedaemon.i0") ?: return false
        val m = findMethodOrNull(daemonDataMgr, "A") ?: return false
        if (!List::class.java.isAssignableFrom(m.returnType)) return false
        methodGetAddedList = m
        return true
    }

    override fun onInstall() {
        val target = methodGetAddedList ?: return
        hook(target) { chain ->
            val original = chain.proceed()
            val cfg = configStore.current()
            if (!cfg.masterEnabled) return@hook original

            val desiredPkgs = cfg.rules.values
                .asSequence()
                .filter { it.isAnyFeatureActive }
                .map { it.packageName }
                .toList()
            if (desiredPkgs.isEmpty()) return@hook original

            @Suppress("UNCHECKED_CAST")
            val baseList = original as? List<String> ?: emptyList()
            val merged = ArrayList<String>(baseList.size + desiredPkgs.size)
            val seen = HashSet<String>(baseList.size + desiredPkgs.size)
            for (pkg in baseList) {
                if (seen.add(pkg)) merged.add(pkg)
            }
            var added = 0
            for (pkg in desiredPkgs) {
                if (seen.add(pkg)) {
                    merged.add(pkg)
                    added++
                }
            }
            if (added == 0) original else merged
        }
    }
}
