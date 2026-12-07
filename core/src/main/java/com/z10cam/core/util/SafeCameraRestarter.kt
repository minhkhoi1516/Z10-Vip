package com.z10cam.core.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.z10cam.core.model.Z10CamConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

enum class CameraRestartOutcome {
    RESTARTED_WITH_ROOT,
    OPENED_APP_INFO_FALLBACK,
    CAMERA_NOT_FOUND,
}

/**
 * Strictly safe TempRoot-friendly restart helper for scoped Vivo apps.
 * ONLY executes hardcoded read-safe process commands:
 *   am force-stop com.android.camera
 *   am force-stop com.vivo.gallery
 * NEVER touches any partition, never runs rm/mount/setprop/dd.
 */
object SafeCameraRestarter {

    suspend fun forceStopAndLaunchCamera(context: Context): CameraRestartOutcome =
        forceStopAndLaunchPackage(context, Z10CamConstants.CAMERA_PACKAGE)

    suspend fun forceStopAndLaunchGallery(context: Context): CameraRestartOutcome =
        forceStopAndLaunchPackage(context, Z10CamConstants.GALLERY_PACKAGE)

    private suspend fun forceStopAndLaunchPackage(
        context: Context,
        packageName: String,
    ): CameraRestartOutcome = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launchIntent = pm.getLaunchIntentForPackage(packageName)
            ?: return@withContext CameraRestartOutcome.CAMERA_NOT_FOUND

        val stopped = tryRootForceStop(packageName)
        if (stopped) {
            delay(280)
            withContext(Dispatchers.Main) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                runCatching { context.startActivity(launchIntent) }
            }
            CameraRestartOutcome.RESTARTED_WITH_ROOT
        } else {
            withContext(Dispatchers.Main) {
                openAppInfo(context, packageName)
            }
            CameraRestartOutcome.OPENED_APP_INFO_FALLBACK
        }
    }

    fun openCameraAppInfo(context: Context) = openAppInfo(context, Z10CamConstants.CAMERA_PACKAGE)

    fun openGalleryAppInfo(context: Context) = openAppInfo(context, Z10CamConstants.GALLERY_PACKAGE)

    private fun openAppInfo(context: Context, packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun launchCamera(context: Context): Boolean = launchPackage(context, Z10CamConstants.CAMERA_PACKAGE)

    fun launchGallery(context: Context): Boolean = launchPackage(context, Z10CamConstants.GALLERY_PACKAGE)

    private fun launchPackage(context: Context, packageName: String): Boolean {
        val launchIntent = context.packageManager
            .getLaunchIntentForPackage(packageName)
            ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    private fun tryRootForceStop(packageName: String): Boolean {
        val cmd = when (packageName) {
            Z10CamConstants.CAMERA_PACKAGE -> "am force-stop com.android.camera"
            Z10CamConstants.GALLERY_PACKAGE -> "am force-stop com.vivo.gallery"
            else -> return false
        }
        return runCatching {
            val process = ProcessBuilder("su", "-c", cmd)
                .redirectErrorStream(true)
                .start()
            val exitCode = process.waitFor()
            exitCode == 0
        }.getOrDefault(false)
    }
}
