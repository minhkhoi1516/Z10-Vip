package com.z10cam.core.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import com.z10cam.core.R
import kotlinx.serialization.Serializable

@Serializable
enum class AppIconPreset(
    val id: String,
    val aliasClassName: String,
    val displayName: String,
    @DrawableRes val previewRes: Int,
) {
    ARYA("arya", "com.z10cam.app.LauncherArya", "Arya", R.drawable.icon_preview_arya),
    MAHIRU("mahiru", "com.z10cam.app.LauncherMahiru", "Mahiru", R.drawable.icon_preview_mahiru),
    KAORUKO("kaoruko", "com.z10cam.app.LauncherKaoruko", "Kaoruko", R.drawable.icon_preview_kaoruko),
    NEKO("neko", "com.z10cam.app.LauncherNeko", "Kirino Iko", R.drawable.icon_preview_neko),
    ;

    companion object {
        fun fromId(id: String?): AppIconPreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: ARYA
    }
}

/**
 * Safely switches between the 4 built-in adaptive launcher icons using <activity-alias>.
 * Enables the chosen alias BEFORE disabling the old aliases so OriginOS Launcher never
 * drops the home-screen shortcut during transition.
 */
object AppIconManager {

    fun currentIcon(context: Context): AppIconPreset {
        val pm = context.packageManager
        val pkg = context.packageName
        for (preset in AppIconPreset.entries) {
            val state = runCatching {
                pm.getComponentEnabledSetting(ComponentName(pkg, preset.aliasClassName))
            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return preset
            }
        }
        return AppIconPreset.ARYA
    }

    fun applyIcon(context: Context, target: AppIconPreset): Boolean = runCatching {
        val pm = context.packageManager
        val pkg = context.packageName
        // 1. Enable target first so launcher always sees an active MAIN/LAUNCHER entry
        pm.setComponentEnabledSetting(
            ComponentName(pkg, target.aliasClassName),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        // 2. Disable all other aliases
        for (preset in AppIconPreset.entries) {
            if (preset == target) continue
            pm.setComponentEnabledSetting(
                ComponentName(pkg, preset.aliasClassName),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
        true
    }.getOrDefault(false)
}
