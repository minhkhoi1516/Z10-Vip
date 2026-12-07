package com.z10cam.app.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import com.z10cam.core.model.Z10CamConstants
import com.z10cam.core.prefs.ConfigRepository
import com.z10cam.core.util.RootToolkit

/**
 * Receives live hook telemetry pushed from our LSPosed module running inside
 * com.android.camera and com.vivo.gallery, and provides a strictly UID-verified
 * KSU/SukiSU soft-reboot bridge for PowerMenu++ inside SystemUI (uid=1000).
 */
class CameraTelemetryProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = context ?: return null
        val callingUid = Binder.getCallingUid()
        val ownUid = ctx.applicationInfo.uid

        if (method == Z10CamConstants.TELEMETRY_METHOD_SOFT_REBOOT) {
            val allowedSystemCaller = callingUid == ownUid ||
                callingUid == Process.SYSTEM_UID ||
                ctx.packageManager.getPackagesForUid(callingUid).orEmpty().any { pkg ->
                    pkg == Z10CamConstants.SYSTEMUI_PACKAGE || pkg == Z10CamConstants.SYSTEMUI_PLUGIN_PACKAGE
                }
            if (!allowedSystemCaller) return null
            val ok = RootToolkit.softRebootBlocking()
            return Bundle().apply { putBoolean("ok", ok) }
        }

        if (method != Z10CamConstants.TELEMETRY_METHOD_REPORT) return null

        if (callingUid != ownUid) {
            val packages = ctx.packageManager.getPackagesForUid(callingUid).orEmpty()
            val allowed = packages.contains(Z10CamConstants.CAMERA_PACKAGE) ||
                packages.contains(Z10CamConstants.GALLERY_PACKAGE)
            if (!allowed) {
                return null
            }
        }

        val payload = extras?.getString(Z10CamConstants.TELEMETRY_EXTRA_JSON) ?: return null
        ConfigRepository.getInstance(ctx).saveTelemetryFromProvider(payload)
        return Bundle.EMPTY
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}
