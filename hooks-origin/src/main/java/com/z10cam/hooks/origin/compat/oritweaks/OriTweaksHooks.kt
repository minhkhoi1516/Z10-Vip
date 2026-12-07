package com.z10cam.hooks.origin.compat.oritweaks

import android.app.Activity
import android.app.Notification
import android.content.Context
import android.content.ContextWrapper
import android.service.notification.StatusBarNotification
import android.util.Log
import android.view.View
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.ConcurrentHashMap

/**
 * Verified PD2453 OriginOS 6 port of the two kept OriTweaks hooks:
 * 1. Hide duplicate music notifications under Music Island:
 *    - OriginOS 6 PD2453 native: `MediaCoordinator$1.shouldFilterOut(NotificationEntry, long)`
 *      dynamically syncs active media player package into `VivoMixMusicPluginManager.supportPkgList`
 *      so SystemUI runs its full native filter + IconManager update cleanly.
 *    - Legacy fallback: `VivoNotiMixMusicController.inMixMusicWhitelist(int, String)`.
 * 2. Instant App Drawer after Recents:
 *    - Verified on PD2453 `BBKLauncher2`: `Workspace.<boolean(DrawerContainerView)>` (`b8`) +
 *      `RecentsPluginHub.getInstance().getRecentsPlugin().forceEndExitToHomeAnim(decorView, false)`.
 */
object OriTweaksHooks {

    @Volatile
    private var legacyMusicWhitelistHooked = false

    @Volatile
    private var os6MediaCoordinatorHooked = false

    @Volatile
    private var launcherDrawerHooked = false

    private val injectedMixMusicPkgs = ConcurrentHashMap.newKeySet<String>()

    fun hookSystemUiPlugin(module: XposedModule, classLoader: ClassLoader) {
        hookOs6MediaCoordinator(module, classLoader)
        hookLegacyNotiMixMusic(module, classLoader)
    }

    private fun hookOs6MediaCoordinator(module: XposedModule, classLoader: ClassLoader) {
        if (os6MediaCoordinatorHooked) return
        val filterCls = runCatching {
            Class.forName(
                "com.android.systemui.statusbar.notification.collection.coordinator.MediaCoordinator\$1",
                false,
                classLoader,
            )
        }.getOrNull() ?: return

        val entryCls = runCatching {
            Class.forName(
                "com.android.systemui.statusbar.notification.collection.NotificationEntry",
                false,
                classLoader,
            )
        }.getOrNull() ?: return

        val method = runCatching {
            filterCls.getDeclaredMethod("shouldFilterOut", entryCls, Long::class.javaPrimitiveType)
                .apply { isAccessible = true }
        }.getOrNull() ?: return

        val depCls = runCatching {
            Class.forName("com.android.systemui.Dependency", false, classLoader)
        }.getOrNull() ?: return

        val mixMgrCls = runCatching {
            Class.forName("com.vivo.systemui.plugin.VivoMixMusicPluginManager", false, classLoader)
        }.getOrNull() ?: return

        val sDepField = runCatching {
            depCls.getDeclaredField("sDependency").apply { isAccessible = true }
        }.getOrNull() ?: return

        val getDepMethod = runCatching {
            depCls.getDeclaredMethod("getDependencyInner", Any::class.java).apply { isAccessible = true }
        }.getOrNull() ?: return

        val supportListField = runCatching {
            mixMgrCls.getDeclaredField("supportPkgList").apply { isAccessible = true }
        }.getOrNull() ?: return

        val mSbnField = runCatching {
            entryCls.getDeclaredField("mSbn").apply { isAccessible = true }
        }.getOrNull()

        val mIsMediaField = runCatching {
            entryCls.getDeclaredField("mIsMedia").apply { isAccessible = true }
        }.getOrNull()

        os6MediaCoordinatorHooked = true
        runCatching {
            module.hook(method)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    runCatching {
                        val cfg = OriginConfigHolder.current()
                        val depInstance = sDepField.get(null)
                        val mgr = if (depInstance != null) getDepMethod.invoke(depInstance, mixMgrCls) else null
                        @Suppress("UNCHECKED_CAST")
                        val pkgList = if (mgr != null) supportListField.get(mgr) as? MutableList<String> else null

                        if (pkgList != null) {
                            if (cfg.masterEnabled && cfg.islandHideDuplicateMusicNoti) {
                                val entry = chain.getArg(0)
                                val sbn = if (entry != null && mSbnField != null) {
                                    mSbnField.get(entry) as? StatusBarNotification
                                } else {
                                    null
                                }
                                val isMediaFlag = if (entry != null && mIsMediaField != null) {
                                    (mIsMediaField.get(entry) as? Boolean) == true
                                } else {
                                    false
                                }
                                val hasMediaSession = sbn?.notification?.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true
                                val pkg = sbn?.packageName
                                if ((isMediaFlag || hasMediaSession) && !pkg.isNullOrBlank()) {
                                    if (!pkgList.contains(pkg)) {
                                        pkgList.add(pkg)
                                        injectedMixMusicPkgs.add(pkg)
                                    }
                                }
                            } else if (injectedMixMusicPkgs.isNotEmpty()) {
                                pkgList.removeAll(injectedMixMusicPkgs)
                                injectedMixMusicPkgs.clear()
                            }
                        }
                    }
                    chain.proceed()
                }
            module.log(
                Log.INFO,
                OriginLiveConfig.TAG,
                "[OriTweaks] Hooked PD2453 OriginOS 6 MediaCoordinator$1.shouldFilterOut (VivoMixMusicPluginManager.supportPkgList)",
            )
        }.onFailure { t ->
            os6MediaCoordinatorHooked = false
            module.log(Log.WARN, OriginLiveConfig.TAG, "[OriTweaks] Failed hooking MediaCoordinator$1: ${t.message}")
        }
    }

    private fun hookLegacyNotiMixMusic(module: XposedModule, classLoader: ClassLoader) {
        if (legacyMusicWhitelistHooked) return
        val cls = runCatching {
            Class.forName("com.vivo.systemui.plugin.notification.VivoNotiMixMusicController", false, classLoader)
        }.getOrNull() ?: return
        val method = runCatching {
            cls.getDeclaredMethod("inMixMusicWhitelist", Int::class.javaPrimitiveType, String::class.java)
                .apply { isAccessible = true }
        }.getOrNull() ?: return

        legacyMusicWhitelistHooked = true
        runCatching {
            module.hook(method)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val cfg = OriginConfigHolder.current()
                    if (cfg.masterEnabled && cfg.islandHideDuplicateMusicNoti) {
                        val pkg = chain.getArg(1) as? String
                        if (!pkg.isNullOrBlank()) {
                            return@intercept true
                        }
                    }
                    chain.proceed()
                }
            module.log(Log.INFO, OriginLiveConfig.TAG, "[OriTweaks] Hooked legacy VivoNotiMixMusicController.inMixMusicWhitelist")
        }.onFailure { t ->
            legacyMusicWhitelistHooked = false
            module.log(Log.WARN, OriginLiveConfig.TAG, "[OriTweaks] Failed hooking legacy inMixMusicWhitelist: ${t.message}")
        }
    }

    fun hookLauncherInstantDrawer(module: XposedModule, classLoader: ClassLoader) {
        if (launcherDrawerHooked) return
        val workspaceCls = runCatching {
            Class.forName("com.bbk.launcher2.ui.Workspace", false, classLoader)
        }.getOrNull() ?: return
        val drawerCls = runCatching {
            Class.forName("com.bbk.launcher2.ui.allapps.DrawerContainerView", false, classLoader)
        }.getOrNull() ?: return
        val hubCls = runCatching {
            Class.forName("com.android.quickstep.recents.plugin.RecentsPluginHub", false, classLoader)
        }.getOrNull() ?: return

        val matches = workspaceCls.declaredMethods.filter { m ->
            m.returnType == Boolean::class.javaPrimitiveType &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == drawerCls
        }
        if (matches.size != 1) {
            module.log(
                Log.WARN,
                OriginLiveConfig.TAG,
                "[OriTweaks] Expected 1 boolean(DrawerContainerView) on Workspace, found ${matches.size}",
            )
            return
        }
        val targetMethod = matches[0].apply { isAccessible = true }
        launcherDrawerHooked = true
        runCatching {
            module.hook(targetMethod)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val cfg = OriginConfigHolder.current()
                    if (cfg.instantAppDrawerEnabled) {
                        val handled = runCatching {
                            val workspaceView = chain.thisObject as? View
                            val decorView = findDecorView(workspaceView)
                            if (decorView != null) {
                                val hub = hubCls.getMethod("getInstance").invoke(null)
                                val plugin = hub?.javaClass?.getMethod("getRecentsPlugin")?.invoke(hub)
                                if (plugin != null) {
                                    val isRunning = plugin.javaClass
                                        .getMethod("isRecentsExitToHomeAnimRunning", View::class.java)
                                        .invoke(plugin, decorView) as? Boolean
                                    if (isRunning == true) {
                                        plugin.javaClass
                                            .getMethod(
                                                "forceEndExitToHomeAnim",
                                                View::class.java,
                                                Boolean::class.javaPrimitiveType,
                                            )
                                            .invoke(plugin, decorView, false)
                                        true
                                    } else {
                                        false
                                    }
                                } else {
                                    false
                                }
                            } else {
                                false
                            }
                        }.getOrDefault(false)
                        if (handled) {
                            return@intercept false
                        }
                    }
                    chain.proceed()
                }
            module.log(
                Log.INFO,
                OriginLiveConfig.TAG,
                "[OriTweaks] Hooked Workspace.${targetMethod.name}(DrawerContainerView) for Instant App Drawer",
            )
        }.onFailure { t ->
            launcherDrawerHooked = false
            module.log(Log.WARN, OriginLiveConfig.TAG, "[OriTweaks] Instant Drawer hook failed: ${t.message}")
        }
    }

    private fun findDecorView(view: View?): View? {
        if (view == null) return null
        var ctx: Context? = view.context
        while (ctx != null) {
            if (ctx is Activity) {
                return ctx.window?.decorView
            }
            ctx = (ctx as? ContextWrapper)?.baseContext
        }
        return view.rootView
    }
}
