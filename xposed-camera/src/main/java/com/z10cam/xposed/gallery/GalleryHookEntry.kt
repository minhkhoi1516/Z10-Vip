package com.z10cam.xposed.gallery

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.z10cam.core.model.CameraConfig
import com.z10cam.core.model.GalleryConfig
import com.z10cam.core.model.HookTelemetryReport
import com.z10cam.core.model.Z10CamConstants
import com.z10cam.xposed.camera.CrashLoopGuard
import com.z10cam.xposed.gallery.hooks.GalleryAiEditorHook
import com.z10cam.xposed.gallery.hooks.GalleryMediaAndHdrHook
import com.z10cam.xposed.gallery.hooks.GallerySwitchHook
import com.z10cam.xposed.gallery.hooks.GalleryWatermarkAndFilterHook
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModuleInterface
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/**
 * Self-contained modular entry point for Vivo Album (`com.vivo.gallery`).
 * Invoked by [com.z10cam.xposed.camera.Z10CamModuleEntry] when `com.vivo.gallery` loads,
 * and structured cleanly so it can be moved verbatim into a future multi-app module.
 */
object GalleryHookEntry {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun onPackageReady(
        xposed: XposedInterface,
        param: XposedModuleInterface.PackageReadyParam,
    ) {
        val startMs = SystemClock.elapsedRealtime()
        val (galleryConfig, camConfig) = loadRemoteConfigs(xposed)
        val dataDir = param.applicationInfo.dataDir
        val crashGuard = CrashLoopGuard(dataDir)
        val safeModeActive = crashGuard.evaluateOnProcessStart(
            autoSafeModeEnabled = camConfig.autoSafeModeEnabled,
            resetNonce = camConfig.safeModeResetNonce,
        )

        val ctx = GalleryHookContext(
            xposed = xposed,
            classLoader = param.classLoader,
            dataDir = dataDir,
            config = galleryConfig,
            customWatermarkDevice = camConfig.customWatermarkDevice,
            safeModeActive = safeModeActive,
            crashCount = crashGuard.state.consecutiveFastCrashes,
            lastCrashReason = crashGuard.state.lastCrashReason,
        )

        ctx.logInfo(
            "Init Album hooks on ${ctx.productModel} (enabled=${galleryConfig.galleryEnabled}, safeMode=$safeModeActive)",
        )

        val reportRef = AtomicReference<HookTelemetryReport?>(null)
        hookApplicationLifecycle(xposed, crashGuard, reportRef)

        if (!galleryConfig.galleryEnabled || safeModeActive) {
            ctx.logInfo(
                if (safeModeActive) "Safe Mode active — stock Vivo Album active"
                else "Album master switch is OFF — stock Vivo Album active",
            )
            reportRef.set(ctx.buildTelemetryReport("", 0L))
            ctx.releaseAfterInit()
            return
        }

        try {
            runGroup(ctx, "AlbumSwitch") { GallerySwitchHook.apply(ctx) }
            runGroup(ctx, "AlbumWatermarkAndFilter") { GalleryWatermarkAndFilterHook.apply(ctx) }
            runGroup(ctx, "AlbumAiEditor") { GalleryAiEditorHook.apply(ctx) }
            runGroup(ctx, "AlbumMediaAndHdr") { GalleryMediaAndHdrHook.apply(ctx) }
        } finally {
            val elapsedMs = SystemClock.elapsedRealtime() - startMs
            ctx.logInfo("Album hook init done in ${elapsedMs}ms")
            reportRef.set(ctx.buildTelemetryReport("", 0L))
            ctx.releaseAfterInit()
        }
    }

    private fun runGroup(ctx: GalleryHookContext, name: String, block: () -> Unit) {
        runCatching(block).onFailure { tr ->
            ctx.logError("Hook group $name threw unexpected error", tr)
        }
    }

    private fun loadRemoteConfigs(xposed: XposedInterface): Pair<GalleryConfig, CameraConfig> {
        return runCatching {
            val prefs = xposed.getRemotePreferences(Z10CamConstants.REMOTE_PREFS_GROUP)
            val rawGallery = prefs.getString(Z10CamConstants.KEY_GALLERY_CONFIG_JSON, null)
            val galleryCfg = if (rawGallery.isNullOrBlank()) {
                GalleryConfig()
            } else {
                json.decodeFromString<GalleryConfig>(rawGallery)
            }
            val rawCam = prefs.getString(Z10CamConstants.KEY_CAMERA_CONFIG_JSON, null)
            val camCfg = if (rawCam.isNullOrBlank()) {
                CameraConfig()
            } else {
                json.decodeFromString<CameraConfig>(rawCam)
            }
            galleryCfg to camCfg
        }.getOrElse { tr ->
            Log.w(Z10CamConstants.LOG_TAG, "[Album] Using default GalleryConfig (remote prefs error: ${tr.message})")
            GalleryConfig() to CameraConfig()
        }
    }

    private fun hookApplicationLifecycle(
        xposed: XposedInterface,
        crashGuard: CrashLoopGuard,
        reportRef: AtomicReference<HookTelemetryReport?>,
    ) {
        runCatching {
            val onCreateMethod = Application::class.java.getDeclaredMethod("onCreate")
            xposed.hook(onCreateMethod)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .setId("z10cam_gallery_lifecycle")
                .intercept { chain ->
                    val app = chain.thisObject as? Application
                    if (app != null) {
                        val appCtx = app.applicationContext
                        crashGuard.installUncaughtExceptionHandler { msg ->
                            Log.e(Z10CamConstants.LOG_TAG, "[Album] $msg")
                        }
                        Handler(Looper.getMainLooper()).postDelayed(
                            {
                                crashGuard.markProcessStable()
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
            Log.w(Z10CamConstants.LOG_TAG, "[Album] Application.onCreate lifecycle hook failed: ${tr.message}")
        }
    }

    private fun pushTelemetryAsync(appContext: Context, baseReport: HookTelemetryReport) {
        thread(name = "z10cam-album-telemetry", isDaemon = true) {
            runCatching {
                val pkgInfo = appContext.packageManager.getPackageInfo(Z10CamConstants.GALLERY_PACKAGE, 0)
                val report = baseReport.copy(
                    targetPackage = Z10CamConstants.GALLERY_PACKAGE,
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
                Log.d(Z10CamConstants.LOG_TAG, "[Album] Telemetry push skipped: ${tr.message}")
            }
        }
    }
}
