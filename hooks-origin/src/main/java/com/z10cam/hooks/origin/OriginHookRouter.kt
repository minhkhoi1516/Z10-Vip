package com.z10cam.hooks.origin

import android.app.Application
import android.util.Log
import com.z10cam.core.model.Z10CamConstants
import com.z10cam.hooks.origin.compat.milkywave.MilkyWaveHookEntry
import com.z10cam.hooks.origin.compat.neorigin.AboutPhoneHook
import com.z10cam.hooks.origin.compat.neorigin.AodMusicCoverHook
import com.z10cam.hooks.origin.compat.neorigin.DownloadIslandHook
import com.z10cam.hooks.origin.compat.neorigin.GoogleSearchHook
import com.z10cam.hooks.origin.compat.neorigin.IslandStyleHook
import com.z10cam.hooks.origin.compat.neorigin.LauncherIslandHook
import com.z10cam.hooks.origin.compat.neorigin.MusicIslandHook
import com.z10cam.hooks.origin.compat.neorigin.MusicMixCardHook
import com.z10cam.hooks.origin.compat.neorigin.PowerMenuHook
import com.z10cam.hooks.origin.compat.neorigin.SoftRebootFrameworkHook
import com.z10cam.hooks.origin.compat.neorigin.SuperXNotificationHook
import com.z10cam.hooks.origin.compat.neorigin.SystemEventsIslandHook
import com.z10cam.hooks.origin.compat.oritweaks.OriTweaksHooks
import com.z10cam.hooks.origin.compat.perspective.PerspectiveHookEntry
import com.z10cam.hooks.origin.rom.AudioAndRecorderUnlockHook
import com.z10cam.hooks.origin.rom.CustomHapticAndSpringHook
import com.z10cam.hooks.origin.rom.FcmPushFixHook
import com.z10cam.hooks.origin.rom.FlagSecureBypassHook
import com.z10cam.hooks.origin.rom.LauncherAnimationPresetHook
import com.z10cam.hooks.origin.rom.LauncherFlagshipHook
import com.z10cam.hooks.origin.rom.MultiFreeformUnlockHook
import com.z10cam.hooks.origin.rom.NotificationBadgeUnlockHook
import com.z10cam.hooks.origin.rom.Q1VideoEnhanceUnlockHook
import com.z10cam.hooks.origin.rom.RestrictedSettingsBypassHook
import com.z10cam.hooks.origin.rom.SafeMediaVolumeUnlockHook
import com.z10cam.hooks.origin.rom.ThermalAnimUnlockHook
import com.z10cam.hooks.origin.rom.UniversalMultiWindowHook
import com.z10cam.hooks.origin.rom.VideoEditorUnlockHook
import com.z10cam.hooks.origin.xcompat.AndroidAppHelper
import com.z10cam.hooks.origin.xcompat.XC_LoadPackage
import com.z10cam.hooks.origin.xcompat.XposedBridge
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Unified LSPosed API 102 router for:
 * - Exact 1:1 ports of Perspective, MilkyWave, NeOrigin (without Power->Gemini), and OriTweaks
 * - Verified PD2453 OriginOS 6 ROM unlocks (SystemUI, Launcher, VideoEditor, AudioFX & SoundRecorder)
 *
 * Hooks install directly in `onPackageReady` / `onSystemServerStarting` without `Application.attach`
 * deferral and without dropping secondary plugin packages (`com.vivo.systemuiplugin`).
 */
object OriginHookRouter {

    private val configAttached = AtomicBoolean(false)
    private val systemServerInitialized = AtomicBoolean(false)
    private val powerReceiverHooked = AtomicBoolean(false)
    private val handledPackageKeys = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var liveConfigRef: OriginLiveConfig? = null

    private val handledPackages = setOf(
        Z10CamConstants.SYSTEMUI_PACKAGE,
        Z10CamConstants.SYSTEMUI_PLUGIN_PACKAGE,
        Z10CamConstants.MUSIC_WIDGET_PACKAGE,
        Z10CamConstants.LAUNCHER_PACKAGE,
        Z10CamConstants.UPSLIDE_PACKAGE,
        Z10CamConstants.SETTINGS_PACKAGE,
        Z10CamConstants.GOOGLE_APP_PACKAGE,
        Z10CamConstants.VIDEO_EDITOR_PACKAGE,
        Z10CamConstants.AUDIO_FX_PACKAGE,
        Z10CamConstants.SOUND_RECORDER_PACKAGE,
        Z10CamConstants.PEM_PACKAGE,
    )

    private fun ensureProcessConfig(module: XposedModule) {
        XposedBridge.attach(module)
        if (configAttached.compareAndSet(false, true)) {
            liveConfigRef = OriginLiveConfig(module).apply { attach() }
        }
    }

    fun onSystemServerStarting(module: XposedModule, param: XposedModuleInterface.SystemServerStartingParam) {
        if (!systemServerInitialized.compareAndSet(false, true)) return
        ensureProcessConfig(module)
        val lpp = XC_LoadPackage.LoadPackageParam(
            Z10CamConstants.SYSTEM_FRAMEWORK_PACKAGE,
            Z10CamConstants.SYSTEM_FRAMEWORK_PACKAGE,
            param.classLoader,
        )
        safeRun(module, "SoftRebootFrameworkHook") { SoftRebootFrameworkHook.hook(lpp) }
        safeRun(module, "GoogleSearchHook.framework") { GoogleSearchHook.hookFramework(lpp) }
        safeRun(module, "SystemEventsIslandHook.framework") { SystemEventsIslandHook.hookLsposedFramework(lpp) }
        safeRun(module, "AudioAndRecorderUnlock.framework") {
            AudioAndRecorderUnlockHook.hookSystemServer(module, param.classLoader)
        }
        safeRun(module, "MultiFreeformUnlock.framework") {
            MultiFreeformUnlockHook.hookSystemServer(module, param.classLoader)
        }
        safeRun(module, "UniversalMultiWindow.framework") {
            UniversalMultiWindowHook.hookSystemServer(module, param.classLoader)
        }
        safeRun(module, "Q1VideoEnhanceUnlock.framework") {
            Q1VideoEnhanceUnlockHook.hookSystemServer(module, param.classLoader)
        }
        safeRun(module, "FlagSecureBypass.framework") {
            FlagSecureBypassHook.hookSystemServer(module, param.classLoader)
        }
        safeRun(module, "SafeMediaVolumeUnlock.framework") {
            SafeMediaVolumeUnlockHook.hookSystemServer(module, param.classLoader)
        }
        safeRun(module, "RestrictedSettingsBypass.framework") {
            RestrictedSettingsBypassHook.hookSystemServer(module, param.classLoader)
        }
        safeRun(module, "FcmPushFix.framework") {
            FcmPushFixHook.hookSystemServer(module, param.classLoader)
        }
        safeRun(module, "NotificationBadgeUnlock.framework") {
            NotificationBadgeUnlockHook.hookSystemServer(module, param.classLoader)
        }
        safeRun(module, "ThermalAnimUnlock.framework") {
            ThermalAnimUnlockHook.hookSystemServer(module, param.classLoader)
        }
    }

    fun onPackageReady(
        module: XposedModule,
        processName: String,
        param: XposedModuleInterface.PackageReadyParam,
    ) {
        val pkg = if (processName == "com.pemPieProcess") Z10CamConstants.PEM_PACKAGE else param.packageName
        if (pkg !in handledPackages) return

        val cl = param.classLoader
        val dedupeKey = "$pkg@${System.identityHashCode(cl)}"
        if (!handledPackageKeys.add(dedupeKey)) return

        ensureProcessConfig(module)

        val lpp = XC_LoadPackage.LoadPackageParam(
            pkg,
            processName.ifBlank { pkg },
            cl,
        )

        when (pkg) {
            Z10CamConstants.SYSTEMUI_PACKAGE -> {
                ensureSystemUiPowerState(module)
                safeRun(module, "Perspective[sysui]") { PerspectiveHookEntry.init(module, pkg, cl) }
                safeRun(module, "MilkyWave[sysui]") { MilkyWaveHookEntry.init(module, pkg, cl) }
                safeRun(module, "IslandStyleHook[sysui]") { IslandStyleHook.hook(lpp) }
                safeRun(module, "DownloadIslandHook[sysui]") { DownloadIslandHook.hook(lpp) }
                safeRun(module, "SuperXNotificationHook[sysui]") { SuperXNotificationHook.hook(lpp) }
                safeRun(module, "SystemEventsIslandHook[sysui]") { SystemEventsIslandHook.hook(lpp) }
                safeRun(module, "PowerMenuHook[sysui]") { PowerMenuHook.hook(lpp) }
                safeRun(module, "AodMusicCoverHook[sysui]") { AodMusicCoverHook.hook(lpp) }
                safeRun(module, "GoogleSearchHook[sysui]") { GoogleSearchHook.hookSystemUi(lpp) }
                safeRun(module, "OriTweaks[sysui]") { OriTweaksHooks.hookSystemUiPlugin(module, cl) }
                safeRun(module, "NotificationBadgeUnlock[sysui]") {
                    NotificationBadgeUnlockHook.hookSystemUiPlugin(module, cl)
                }
                safeRun(module, "CustomHapticSpring[sysui]") {
                    CustomHapticAndSpringHook.hook(module, cl)
                }
                safeRun(module, "ThermalAnimUnlock[sysui]") {
                    ThermalAnimUnlockHook.hookSystemUiBlurFps(module, cl)
                }

                // The Control Center music card is a separate plugin APK (com.vivo.musicmixcard)
                // loaded into the SystemUI process with its own ClassLoader.
                MusicMixCardWatcher.onPluginClassLoaderReady(module, cl) { pluginCl ->
                    safeRun(module, "MusicMixCardHook") { MusicMixCardHook.hook(pluginCl) }
                }

                // Fallback plugin ClassLoader trigger in case SystemUIPlugin loads without a separate onPackageReady
                SystemUiPluginWatcher.onPluginClassLoaderReady(module, cl) { pluginCl ->
                    val pluginLpp = XC_LoadPackage.LoadPackageParam(
                        Z10CamConstants.SYSTEMUI_PLUGIN_PACKAGE,
                        lpp.processName,
                        pluginCl,
                    )
                    safeRun(module, "Perspective[plugin-watch]") {
                        PerspectiveHookEntry.init(module, Z10CamConstants.SYSTEMUI_PLUGIN_PACKAGE, pluginCl)
                    }
                    safeRun(module, "MilkyWave[plugin-watch]") {
                        MilkyWaveHookEntry.init(module, Z10CamConstants.SYSTEMUI_PLUGIN_PACKAGE, pluginCl)
                    }
                    safeRun(module, "IslandStyleHook[plugin-watch]") { IslandStyleHook.hook(pluginLpp) }
                    safeRun(module, "DownloadIslandHook[plugin-watch]") { DownloadIslandHook.hook(pluginLpp) }
                    safeRun(module, "SuperXNotificationHook[plugin-watch]") { SuperXNotificationHook.hook(pluginLpp) }
                    safeRun(module, "SystemEventsIslandHook[plugin-watch]") { SystemEventsIslandHook.hook(pluginLpp) }
                    safeRun(module, "PowerMenuHook[plugin-watch]") { PowerMenuHook.hook(pluginLpp) }
                    safeRun(module, "AodMusicCoverHook[plugin-watch]") { AodMusicCoverHook.hook(pluginLpp) }
                    safeRun(module, "OriTweaks[plugin-watch]") { OriTweaksHooks.hookSystemUiPlugin(module, pluginCl) }
                    safeRun(module, "NotificationBadgeUnlock[plugin-watch]") {
                        NotificationBadgeUnlockHook.hookSystemUiPlugin(module, pluginCl)
                    }
                    safeRun(module, "CustomHapticSpring[plugin-watch]") {
                        CustomHapticAndSpringHook.hook(module, pluginCl)
                    }
                    safeRun(module, "ThermalAnimUnlock[plugin-watch]") {
                        ThermalAnimUnlockHook.hookSystemUiBlurFps(module, pluginCl)
                    }
                }
            }

            Z10CamConstants.SYSTEMUI_PLUGIN_PACKAGE -> {
                ensureSystemUiPowerState(module)
                safeRun(module, "Perspective[plugin]") { PerspectiveHookEntry.init(module, pkg, cl) }
                safeRun(module, "MilkyWave[plugin]") { MilkyWaveHookEntry.init(module, pkg, cl) }
                safeRun(module, "IslandStyleHook[plugin]") { IslandStyleHook.hook(lpp) }
                safeRun(module, "DownloadIslandHook[plugin]") { DownloadIslandHook.hook(lpp) }
                safeRun(module, "SuperXNotificationHook[plugin]") { SuperXNotificationHook.hook(lpp) }
                safeRun(module, "SystemEventsIslandHook[plugin]") { SystemEventsIslandHook.hook(lpp) }
                safeRun(module, "PowerMenuHook[plugin]") { PowerMenuHook.hook(lpp) }
                safeRun(module, "AodMusicCoverHook[plugin]") { AodMusicCoverHook.hook(lpp) }
                safeRun(module, "OriTweaks[plugin]") { OriTweaksHooks.hookSystemUiPlugin(module, cl) }
                safeRun(module, "NotificationBadgeUnlock[plugin]") {
                    NotificationBadgeUnlockHook.hookSystemUiPlugin(module, cl)
                }
                safeRun(module, "CustomHapticSpring[plugin]") {
                    CustomHapticAndSpringHook.hook(module, cl)
                }
                safeRun(module, "ThermalAnimUnlock[plugin]") {
                    ThermalAnimUnlockHook.hookSystemUiBlurFps(module, cl)
                }
            }

            Z10CamConstants.MUSIC_WIDGET_PACKAGE -> {
                safeRun(module, "MusicIslandHook") { MusicIslandHook.hook(lpp) }
            }

            Z10CamConstants.LAUNCHER_PACKAGE -> {
                safeRun(module, "LauncherIslandHook") { LauncherIslandHook.hook(lpp) }
                safeRun(module, "OriTweaks[launcher]") { OriTweaksHooks.hookLauncherInstantDrawer(module, cl) }
                safeRun(module, "LauncherFlagshipHook") { LauncherFlagshipHook.hook(module, cl) }
                safeRun(module, "LauncherAnimPresetHook") { LauncherAnimationPresetHook.hook(module, cl) }
            }

            Z10CamConstants.UPSLIDE_PACKAGE -> {
                safeRun(module, "GoogleSearchHook[upslide]") { GoogleSearchHook.hookVivoUpslide(lpp) }
            }

            Z10CamConstants.SETTINGS_PACKAGE -> {
                safeRun(module, "AboutPhoneHook") { AboutPhoneHook.hook(lpp) }
                safeRun(module, "AudioUnlock[settings]") { AudioAndRecorderUnlockHook.hookSettings(module, cl) }
                safeRun(module, "RestrictedSettingsBypass[settings]") {
                    RestrictedSettingsBypassHook.hookSettings(module, cl)
                }
                safeRun(module, "NotificationBadgeUnlock[settings]") {
                    NotificationBadgeUnlockHook.hookSystemUiPlugin(module, cl)
                }
            }

            Z10CamConstants.GOOGLE_APP_PACKAGE -> {
                safeRun(module, "GoogleSearchHook[google]") { GoogleSearchHook.hookGoogleApp(lpp) }
            }

            Z10CamConstants.VIDEO_EDITOR_PACKAGE -> {
                safeRun(module, "VideoEditorUnlockHook") { VideoEditorUnlockHook.hook(module, cl) }
            }

            Z10CamConstants.AUDIO_FX_PACKAGE -> {
                safeRun(module, "AudioUnlockHook") { AudioAndRecorderUnlockHook.hookAudioFx(module, cl) }
            }

            Z10CamConstants.SOUND_RECORDER_PACKAGE -> {
                safeRun(module, "SoundRecorderUnlockHook") { AudioAndRecorderUnlockHook.hookSoundRecorder(module, cl) }
            }

            Z10CamConstants.PEM_PACKAGE -> {
                safeRun(module, "FcmPushFix[pem]") { FcmPushFixHook.hookPem(module, cl) }
                safeRun(module, "ThermalAnimUnlock[pem]") { ThermalAnimUnlockHook.hookPem(module, cl) }
            }
        }
    }

    private fun ensureSystemUiPowerState(module: XposedModule) {
        if (!powerReceiverHooked.compareAndSet(false, true)) return
        val existing = AndroidAppHelper.currentApplication()
        if (existing != null) {
            SystemUiPowerState.ensureRegistered(existing)
            return
        }
        runCatching {
            val onCreate = Application::class.java.getDeclaredMethod("onCreate")
            module.hook(onCreate)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val res = chain.proceed()
                    val app = chain.thisObject as? Application
                    if (app != null) {
                        SystemUiPowerState.ensureRegistered(app)
                    }
                    res
                }
        }
    }

    private inline fun safeRun(module: XposedModule, tag: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            module.log(Log.WARN, OriginLiveConfig.TAG, "[$tag] init failed: ${t.message}", t)
        }
    }
}
