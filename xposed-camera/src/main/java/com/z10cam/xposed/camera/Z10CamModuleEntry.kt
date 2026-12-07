package com.z10cam.xposed.camera

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.z10cam.core.model.CameraConfig
import com.z10cam.core.model.HookTelemetryReport
import com.z10cam.core.model.Z10CamConstants
import com.z10cam.xposed.camera.hooks.AudioAndShutterSoundHook
import com.z10cam.xposed.camera.hooks.BatteryAndUxHook
import com.z10cam.xposed.camera.hooks.CameraBlurUiHook
import com.z10cam.xposed.camera.hooks.ExperimentalHalHook
import com.z10cam.xposed.camera.hooks.LeicaLutHook
import com.z10cam.xposed.camera.hooks.ProCameraUnlocksHook
import com.z10cam.xposed.camera.hooks.QualityAndBitrateHook
import com.z10cam.xposed.camera.hooks.RawFeatureOverrideHook
import com.z10cam.xposed.camera.hooks.ShutterWaveHook
import com.z10cam.xposed.camera.hooks.ThermalRelaxHook
import com.z10cam.xposed.camera.hooks.WatermarkHook
import com.z10cam.xposed.camera.hooks.ZeissAndHorizonHook
import com.z10cam.xposed.camera.hooks.ZoomShortcutHook
import com.z10cam.xposed.gallery.GalleryHookEntry
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/**
 * LibXposed API 102 Static-Scope entry point (scoped exclusively to com.android.camera).
 * Zero system/vendor modifications — TempRoot safe.
 * Zero retained HookContext / ClassLoader / DexKit memory after startup completes.
 */
open class Z10CamModuleEntry : XposedModule() {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        runCatching {
            log(
                Log.INFO,
                Z10CamConstants.LOG_TAG,
                "Arya Z10 loaded in ${param.processName} (API=${getApiVersion()}, framework=${getFrameworkName()} ${getFrameworkVersion()})",
            )
        }
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        if (!param.isFirstPackage) return
        when (param.packageName) {
            Z10CamConstants.GALLERY_PACKAGE -> {
                GalleryHookEntry.onPackageReady(this, param)
                return
            }
            Z10CamConstants.CAMERA_PACKAGE -> Unit
            else -> return
        }

        val startMs = SystemClock.elapsedRealtime()
        val (config, customLutB64) = loadRemoteConfig()
        val dataDir = param.applicationInfo.dataDir
        val crashGuard = CrashLoopGuard(dataDir)
        val safeModeActive = crashGuard.evaluateOnProcessStart(
            autoSafeModeEnabled = config.autoSafeModeEnabled,
            resetNonce = config.safeModeResetNonce,
        )

        val ctx = HookContext(
            xposed = this,
            classLoader = param.classLoader,
            apkPath = param.applicationInfo.sourceDir,
            dataDir = dataDir,
            config = config,
            safeModeActive = safeModeActive,
            crashCount = crashGuard.state.consecutiveFastCrashes,
            lastCrashReason = crashGuard.state.lastCrashReason,
            customLutPngB64 = customLutB64,
        )

        ctx.logInfo(
            "Init Arya Z10 Camera on ${ctx.productModel} (master=${config.masterEnabled}, safeMode=$safeModeActive, cache=${ctx.dexCache.isLoadedFromDisk})",
        )

        val reportRef = AtomicReference<HookTelemetryReport?>(null)
        hookApplicationLifecycle(crashGuard, reportRef)

        if (!config.masterEnabled) {
            ctx.logInfo("Master switch is OFF — stock VivoCamera active")
            reportRef.set(ctx.buildTelemetryReport("", 0L))
            ctx.releaseAfterInit()
            return
        }

        try {
            // Tier 1 Safe Hooks
            runGroup(ctx, "QualityAndBitrate") { QualityAndBitrateHook.apply(ctx) }
            runGroup(ctx, "ZeissAndHorizon") { ZeissAndHorizonHook.apply(ctx) }
            runGroup(ctx, "ProCameraUnlocks") { ProCameraUnlocksHook.apply(ctx) }
            runGroup(ctx, "ZoomShortcut") { ZoomShortcutHook.apply(ctx) }
            runGroup(ctx, "LeicaLut") { LeicaLutHook.apply(ctx) }
            runGroup(ctx, "Watermark") { WatermarkHook.apply(ctx) }
            runGroup(ctx, "AudioAndShutterSound") { AudioAndShutterSoundHook.apply(ctx) }
            runGroup(ctx, "BatteryAndUx") { BatteryAndUxHook.apply(ctx) }
            runGroup(ctx, "CameraBlurUi") { CameraBlurUiHook.apply(ctx) }
            runGroup(ctx, "ShutterWave") { ShutterWaveHook.apply(ctx) }
            runGroup(ctx, "ThermalRelax") { ThermalRelaxHook.apply(ctx) }

            // Tier 2 Experimental HAL Hooks (auto-skipped if Safe Mode active)
            runGroup(ctx, "ExperimentalHal") { ExperimentalHalHook.apply(ctx) }

            // Tier 3 Feature Lab Raw Overrides (auto-skipped if Safe Mode active)
            runGroup(ctx, "RawFeatureOverride") { RawFeatureOverrideHook.apply(ctx) }

            // ART Deoptimization pass (served from disk cache on subsequent boots -> ~1ms, 0 native RAM)
            runGroup(ctx, "ArtDeopt") { ctx.flushCallerDeoptimizations() }
        } finally {
            val elapsedMs = SystemClock.elapsedRealtime() - startMs
            ctx.logInfo("Arya Z10 Camera init done in ${elapsedMs}ms")
            val finalSnapshot = ctx.buildTelemetryReport("", 0L)
            reportRef.set(finalSnapshot)
            // Release HookContext, ClassLoader refs, and DexKit immediately — zero retained memory!
            ctx.releaseAfterInit()
        }
    }

    private fun runGroup(ctx: HookContext, name: String, block: () -> Unit) {
        runCatching(block).onFailure { tr ->
            ctx.logError("Hook group $name threw unexpected error", tr)
        }
    }

    private fun loadRemoteConfig(): Pair<CameraConfig, String?> {
        return runCatching {
            val prefs = getRemotePreferences(Z10CamConstants.REMOTE_PREFS_GROUP)
            val raw = prefs.getString(Z10CamConstants.KEY_CAMERA_CONFIG_JSON, null)
            val cfg = if (raw.isNullOrBlank()) {
                CameraConfig()
            } else {
                json.decodeFromString<CameraConfig>(raw)
            }
            val customLut = if (cfg.leicaColorProfile == 6) {
                prefs.getString(Z10CamConstants.KEY_CUSTOM_LUT_PNG_B64, null)
            } else {
                null
            }
            cfg to customLut
        }.getOrElse { tr ->
            Log.w(Z10CamConstants.LOG_TAG, "Using default CameraConfig (remote prefs error: ${tr.message})")
            CameraConfig() to null
        }
    }

    private fun hookApplicationLifecycle(
        crashGuard: CrashLoopGuard,
        reportRef: AtomicReference<HookTelemetryReport?>,
    ) {
        runCatching {
            val onCreateMethod = Application::class.java.getDeclaredMethod("onCreate")
            hook(onCreateMethod)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .setId("z10cam_app_lifecycle")
                .intercept { chain ->
                    val app = chain.thisObject as? Application
                    if (app != null) {
                        val appCtx = app.applicationContext
                        crashGuard.installUncaughtExceptionHandler { msg ->
                            Log.e(Z10CamConstants.LOG_TAG, msg)
                        }
                        Handler(Looper.getMainLooper()).postDelayed(
                            {
                                crashGuard.markProcessStable()
                                // Final push & release reportRef memory completely
                                reportRef.getAndSet(null)?.let { report ->
                                    pushTelemetryAsync(appCtx, report.copy(crashCount = 0))
                                }
                            },
                            CrashLoopGuard.STABLE_UPTIME_MS,
                        )
                    }
                    val res = chain.proceed()
                    if (app != null) {
                        reportRef.get()?.let { report ->
                            pushTelemetryAsync(app.applicationContext, report)
                        }
                    }
                    res
                }
        }.onFailure { tr ->
            Log.w(Z10CamConstants.LOG_TAG, "Application.onCreate lifecycle hook failed: ${tr.message}")
        }
    }

    private fun pushTelemetryAsync(appContext: Context, baseReport: HookTelemetryReport) {
        thread(name = "z10cam-telemetry", isDaemon = true) {
            runCatching {
                val pkgInfo = appContext.packageManager.getPackageInfo(Z10CamConstants.CAMERA_PACKAGE, 0)
                val report = baseReport.copy(
                    cameraVersionName = pkgInfo.versionName.orEmpty(),
                    cameraVersionCode = pkgInfo.longVersionCode,
                )
                val payload = json.encodeToString(report)
                val bundle = Bundle().apply {
                    putString(Z10CamConstants.TELEMETRY_EXTRA_JSON, payload)
                }
                appContext.contentResolver.call(
                    Uri.parse("content://${Z10CamConstants.TELEMETRY_AUTHORITY}"),
                    Z10CamConstants.TELEMETRY_METHOD_REPORT,
                    null,
                    bundle,
                )
            }.onFailure { tr ->
                Log.d(Z10CamConstants.LOG_TAG, "Telemetry push skipped: ${tr.message}")
            }
        }
    }
}
