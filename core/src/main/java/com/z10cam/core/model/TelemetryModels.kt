package com.z10cam.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class HookEntryState {
    HOOKED,
    DEOPTIMIZED,
    SKIPPED,
    FAILED,
}

@Serializable
data class HookStatusEntry(
    val group: String,
    val target: String,
    val state: HookEntryState,
    val detail: String = "",
)

@Serializable
data class HookTelemetryReport(
    val targetPackage: String = Z10CamConstants.CAMERA_PACKAGE,
    val timestampMs: Long = 0L,
    val cameraVersionName: String = "",
    val cameraVersionCode: Long = 0L,
    val productModel: String = "",
    val hookedCount: Int = 0,
    val deoptimizedCount: Int = 0,
    val failedCount: Int = 0,
    val safeModeActive: Boolean = false,
    val crashCount: Int = 0,
    val lastCrashReason: String = "",
    val entries: List<HookStatusEntry> = emptyList(),
    val logs: List<String> = emptyList(),
)

@Serializable
data class DiscoveredFeature(
    val target: String, // "FeatureConfig" | "FeatureConfigMeat" | "FeatureManager"
    val className: String,
    val methodName: String,
    val returnType: String, // "boolean" | "int" | "float" | "string" | "enum"
    val paramTypes: List<String> = emptyList(),
) {
    val overrideKey: String get() = "$target:$methodName"
}

data class XposedRuntimeStatus(
    val serviceBound: Boolean = false,
    val frameworkName: String = "",
    val frameworkVersion: String = "",
    val apiVersion: Int = 0,
    val cameraInScope: Boolean = false,
    val cameraInstalled: Boolean = false,
    val cameraVersionName: String = "",
    val cameraVersionCode: Long = 0L,
    val galleryInScope: Boolean = false,
    val galleryInstalled: Boolean = false,
    val galleryVersionName: String = "",
    val galleryVersionCode: Long = 0L,
    val gameCubeInScope: Boolean = false,
    val gameWatchInScope: Boolean = false,
    val pemInScope: Boolean = false,
    val androidInScope: Boolean = false,
    val systemUiInScope: Boolean = false,
    val musicWidgetInScope: Boolean = false,
    val launcherInScope: Boolean = false,
    val settingsInScope: Boolean = false,
    val googleInScope: Boolean = false,
    val videoEditorInScope: Boolean = false,
    val audioFxInScope: Boolean = false,
    val soundRecorderInScope: Boolean = false,
    val activeScopeCount: Int = 0,
    val vivoToolInstalled: Boolean = false,
    val deviceProduct: String = "",
    val deviceModel: String = "",
)

object Z10CamConstants {
    const val MODULE_PACKAGE = "com.arya.z10suite"
    const val CAMERA_PACKAGE = "com.android.camera"
    const val GALLERY_PACKAGE = "com.vivo.gallery"
    const val GAMECUBE_PACKAGE = "com.vivo.gamecube"
    const val GAMEWATCH_PACKAGE = "com.vivo.gamewatch"
    const val PEM_PACKAGE = "com.vivo.pem"
    const val SYSTEM_FRAMEWORK_PACKAGE = "android"
    const val SYSTEMUI_PACKAGE = "com.android.systemui"
    const val SYSTEMUI_PLUGIN_PACKAGE = "com.vivo.systemuiplugin"
    const val MUSIC_WIDGET_PACKAGE = "com.vivo.musicwidgetmix"
    const val LAUNCHER_PACKAGE = "com.bbk.launcher2"
    const val UPSLIDE_PACKAGE = "com.vivo.upslide"
    const val SETTINGS_PACKAGE = "com.android.settings"
    const val GOOGLE_APP_PACKAGE = "com.google.android.googlequicksearchbox"
    const val VIDEO_EDITOR_PACKAGE = "com.vivo.videoeditor"
    const val AUDIO_FX_PACKAGE = "com.vivo.audiofx"
    const val SOUND_RECORDER_PACKAGE = "com.android.bbksoundrecorder"
    const val VIVO_TOOL_PACKAGE = "com.skb8.vivotool"

    const val REMOTE_PREFS_GROUP = "arya_z10_config"
    const val KEY_CAMERA_CONFIG_JSON = "camera_config_json"
    const val KEY_GALLERY_CONFIG_JSON = "gallery_config_json"
    const val KEY_GAMECUBE_CONFIG_JSON = "gamecube_config_json"
    const val KEY_ORIGIN_CONFIG_JSON = "origin_config_json"
    const val KEY_CUSTOM_LUT_PNG_B64 = "custom_lut_png_b64"

    const val TELEMETRY_AUTHORITY = "com.arya.z10suite.telemetry"
    const val BACKDROP_AUTHORITY = "com.arya.z10suite.backdrop"
    const val TELEMETRY_METHOD_REPORT = "report_telemetry"
    const val TELEMETRY_METHOD_SOFT_REBOOT = "ksu_soft_reboot"
    const val TELEMETRY_EXTRA_JSON = "telemetry_json"
    const val ACTION_TRIGGER_CTS = "com.arya.z10suite.ACTION_TRIGGER_CTS"
    const val ACTION_TRIGGER_CTS_LEGACY = "io.github.origincts.START_CTS"
    const val ACTION_DOWNLOAD_STATE = "com.arya.z10suite.ACTION_DOWNLOAD_STATE"
    const val ACTION_SOFT_REBOOT = "com.arya.z10suite.ACTION_SOFT_REBOOT"
    const val LOG_TAG = "Z10Vip"
}
