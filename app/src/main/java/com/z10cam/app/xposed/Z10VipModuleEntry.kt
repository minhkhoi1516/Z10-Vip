package com.z10cam.app.xposed

import android.util.Log
import com.z10cam.core.model.Z10CamConstants
import com.z10cam.hooks.gamecube.GameCubeHookRouter
import com.z10cam.hooks.origin.OriginHookRouter
import com.z10cam.xposed.camera.Z10CamModuleEntry
import io.github.libxposed.api.XposedModuleInterface

/**
 * Z10 Vip All-in-One LSPosed API 102 Entry Point (`com.arya.z10suite`).
 *
 * Clean multi-pillar routing:
 * - `com.android.camera` & `com.vivo.gallery` -> Golden baseline `Z10CamModuleEntry`
 * - `com.vivo.gamecube` / `com.vivo.gamewatch` / `com.vivo.pem` / `android` -> `GameCubeHookRouter`
 * - `com.android.systemui` / `com.vivo.systemuiplugin` / `com.vivo.musicwidgetmix` /
 *   `com.bbk.launcher2` / `com.vivo.upslide` / `com.android.settings` / `googlequicksearchbox` /
 *   `com.vivo.videoeditor` / `com.vivo.audiofx` / `com.android.bbksoundrecorder` / `android`
 *   -> `OriginHookRouter`
 */
class Z10VipModuleEntry : Z10CamModuleEntry() {

    @Volatile
    private var currentProcessName: String = ""

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        currentProcessName = param.processName
        runCatching {
            log(
                Log.INFO,
                Z10CamConstants.LOG_TAG,
                "Z10 Vip loaded in ${param.processName} (systemServer=${param.isSystemServer}, API=${getApiVersion()})",
            )
        }
    }

    override fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        GameCubeHookRouter.onSystemServerStarting(this, param)
        OriginHookRouter.onSystemServerStarting(this, param)
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        when (param.packageName) {
            Z10CamConstants.CAMERA_PACKAGE,
            Z10CamConstants.GALLERY_PACKAGE -> {
                if (!param.isFirstPackage) return
                super.onPackageReady(param)
            }

            Z10CamConstants.GAMECUBE_PACKAGE,
            Z10CamConstants.GAMEWATCH_PACKAGE -> {
                if (!param.isFirstPackage) return
                GameCubeHookRouter.onPackageReady(this, currentProcessName, param)
            }

            Z10CamConstants.PEM_PACKAGE -> {
                if (!param.isFirstPackage) return
                GameCubeHookRouter.onPackageReady(this, currentProcessName, param)
                OriginHookRouter.onPackageReady(this, currentProcessName, param)
            }

            else -> {
                if (param.isFirstPackage && currentProcessName == "com.pemPieProcess") {
                    GameCubeHookRouter.onPackageReady(this, currentProcessName, param)
                    OriginHookRouter.onPackageReady(this, currentProcessName, param)
                } else {
                    // Never filter out secondary plugin packages (e.g. com.vivo.systemuiplugin inside com.android.systemui)!
                    OriginHookRouter.onPackageReady(this, currentProcessName, param)
                }
            }
        }
    }
}
