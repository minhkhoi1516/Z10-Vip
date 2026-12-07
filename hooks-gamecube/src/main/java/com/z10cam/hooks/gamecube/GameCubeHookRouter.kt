package com.z10cam.hooks.gamecube

import android.app.Application
import android.content.Context
import android.util.Log
import com.z10cam.hooks.gamecube.gamecube.ControlsAndCapabilitiesGroup
import com.z10cam.hooks.gamecube.gamecube.DaemonEnrollGroup
import com.z10cam.hooks.gamecube.gamecube.GameSidebarAppearanceGroup
import com.z10cam.hooks.gamecube.gamecube.MonsterVisualPolishGroup
import com.z10cam.hooks.gamecube.gamecube.Q1FrameInterGroup
import com.z10cam.hooks.gamecube.gamecube.Q1SuperResGroup
import com.z10cam.hooks.gamecube.gamewatch.GameWatchUnifiedGroup
import com.z10cam.hooks.gamecube.thermal.PemThermalGroup
import com.z10cam.hooks.gamecube.thermal.SystemThermalAndRrmGroup
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Unified LSPosed API 102 router for ALL GameCube Q1, GameWatch, PEM Thermal, and
 * System Thermal/RRM hooks inside Z10 Vip.
 */
object GameCubeHookRouter {

    private val processInitialized = AtomicBoolean(false)
    private val systemServerInitialized = AtomicBoolean(false)

    fun onSystemServerStarting(module: XposedModule, param: XposedModuleInterface.SystemServerStartingParam) {
        if (!systemServerInitialized.compareAndSet(false, true)) return
        runCatching {
            val liveConfig = GameCubeLiveConfig(module).apply { attach() }
            SystemThermalAndRrmGroup(module, param.classLoader, liveConfig).install()
        }.onFailure { t ->
            module.log(Log.WARN, GameCubeBaselineGuard.TAG, "SystemServer thermal init failed: ${t.message}")
        }
    }

    fun onPackageReady(
        module: XposedModule,
        processName: String,
        param: XposedModuleInterface.PackageReadyParam,
    ) {
        if (!param.isFirstPackage) return
        val pkg = param.packageName

        val isGameCube = pkg == GameCubeBaselineGuard.PKG_GAMECUBE &&
            (processName == "com.vivo.gamecube:daemon" || processName == "com.vivo.gamecube:assistantui")
        val isGameWatch = pkg == GameCubeBaselineGuard.PKG_GAMEWATCH
        val isPem = pkg == GameCubeBaselineGuard.PKG_PEM || processName == GameCubeBaselineGuard.PROC_PEM_OS6

        if (!isGameCube && !isGameWatch && !isPem) return

        val targetClassLoader = param.classLoader
        runCatching {
            val attachMethod = Application::class.java.getDeclaredMethod("attach", Context::class.java)
            module.hook(attachMethod)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val res = chain.proceed()
                    if (processInitialized.compareAndSet(false, true)) {
                        val ctx = chain.getArg(0) as? Context
                        if (ctx != null) {
                            bootstrapUserSpace(module, pkg, processName, targetClassLoader, ctx)
                        }
                    }
                    res
                }
        }.onFailure { t ->
            module.log(Log.ERROR, GameCubeBaselineGuard.TAG, "attach hook failed for $pkg/$processName", t)
        }
    }

    private fun bootstrapUserSpace(
        module: XposedModule,
        pkg: String,
        processName: String,
        classLoader: ClassLoader,
        context: Context,
    ) {
        val liveConfig = GameCubeLiveConfig(module).apply { attach() }
        val cfg = liveConfig.current()

        if ((pkg == GameCubeBaselineGuard.PKG_GAMECUBE || pkg == GameCubeBaselineGuard.PKG_GAMEWATCH) &&
            !GameCubeBaselineGuard.verifyUserSpaceTarget(context, pkg, cfg.strictSha256Guard)
        ) {
            module.log(Log.WARN, GameCubeBaselineGuard.TAG, "strict SHA-256 guard skipped $pkg")
            return
        }

        when {
            pkg == GameCubeBaselineGuard.PKG_GAMECUBE && processName == "com.vivo.gamecube:daemon" -> {
                DaemonEnrollGroup(module, classLoader, liveConfig).install()
            }

            pkg == GameCubeBaselineGuard.PKG_GAMECUBE && processName == "com.vivo.gamecube:assistantui" -> {
                Q1FrameInterGroup(module, classLoader, liveConfig).install()
                Q1SuperResGroup(module, classLoader, liveConfig).install()
                MonsterVisualPolishGroup(module, classLoader, liveConfig).install()
                ControlsAndCapabilitiesGroup(module, classLoader, liveConfig, context).install()
                GameSidebarAppearanceGroup(module, classLoader, liveConfig).install()
            }

            pkg == GameCubeBaselineGuard.PKG_GAMEWATCH -> {
                GameWatchUnifiedGroup(module, classLoader, liveConfig, context).install()
            }

            pkg == GameCubeBaselineGuard.PKG_PEM || processName == GameCubeBaselineGuard.PROC_PEM_OS6 -> {
                PemThermalGroup(module, classLoader, liveConfig).install()
            }
        }
    }
}
