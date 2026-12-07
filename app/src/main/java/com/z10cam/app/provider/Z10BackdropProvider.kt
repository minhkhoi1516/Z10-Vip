package com.z10cam.app.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import android.os.Process
import com.z10cam.core.model.Z10CamConstants
import com.z10cam.core.util.MediaBackdropStore
import java.io.File
import java.io.FileNotFoundException
import java.util.Locale

/**
 * Unified read-only ContentProvider (`com.arya.z10suite.backdrop`) securely sharing
 * local user-picked media (GameCube sidebar images/GIFs/MP4s, Origin Island expanded wallpaper,
 * AboutPhone custom banner) exclusively with verified Vivo/OriginOS system scopes and this app.
 */
class Z10BackdropProvider : ContentProvider() {

    private val allowedPackages = setOf(
        Z10CamConstants.GAMECUBE_PACKAGE,
        Z10CamConstants.SYSTEMUI_PACKAGE,
        Z10CamConstants.SYSTEMUI_PLUGIN_PACKAGE,
        Z10CamConstants.SETTINGS_PACKAGE,
        Z10CamConstants.SYSTEM_FRAMEWORK_PACKAGE,
    )

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("Read-only provider")

        val callingUid = Binder.getCallingUid()
        if (callingUid != Process.myUid()) {
            val callingPkg = callingPackage
            val allowed = (callingUid == Process.SYSTEM_UID) ||
                (callingPkg != null && allowedPackages.contains(callingPkg))
            if (!allowed) {
                throw SecurityException("Access denied for $callingPkg ($callingUid)")
            }
        }

        val name = uri.lastPathSegment
        if (!MediaBackdropStore.isSafeMediaFileName(name)) {
            throw FileNotFoundException("Invalid media name: $uri")
        }
        val ctx = context ?: throw FileNotFoundException("Context unavailable")
        val target = File(MediaBackdropStore.studioDir(ctx), name!!)
        if (!target.isFile) {
            throw FileNotFoundException(target.absolutePath)
        }
        return ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String {
        val name = uri.lastPathSegment?.lowercase(Locale.US) ?: return "application/octet-stream"
        return when {
            name.endsWith(".mp4") || name.endsWith(".m4v") -> "video/mp4"
            name.endsWith(".webm") || name.endsWith(".mkv") -> "video/webm"
            name.endsWith(".png") || name.endsWith(".apng") -> "image/png"
            name.endsWith(".webp") -> "image/webp"
            name.endsWith(".gif") -> "image/gif"
            else -> "image/jpeg"
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("Read-only provider")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Read-only provider")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException("Read-only provider")
}
