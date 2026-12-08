package com.z10cam.core.prefs

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.z10cam.core.model.AppLanguage
import com.z10cam.core.model.AppPreferencesBundle
import com.z10cam.core.model.CameraConfig
import com.z10cam.core.model.CameraPreset
import com.z10cam.core.model.CouiAppearanceState
import com.z10cam.core.model.FeatureOverrideValue
import com.z10cam.core.model.FullBackupPayload
import com.z10cam.core.model.GalleryConfig
import com.z10cam.core.model.GalleryPreset
import com.z10cam.core.model.GameAppRule
import com.z10cam.core.model.GameCubeConfig
import com.z10cam.core.model.HookTelemetryReport
import com.z10cam.core.model.LocalThemePackage
import com.z10cam.core.model.MiuixAppearanceState
import com.z10cam.core.model.OriginSystemConfig
import com.z10cam.core.model.StudioCustomization
import com.z10cam.core.model.UiEngine
import com.z10cam.core.model.XposedRuntimeStatus
import com.z10cam.core.model.Z10CamConstants
import com.z10cam.core.util.AppIconManager
import com.z10cam.core.util.AppIconPreset
import com.z10cam.core.util.MediaBackdropStore
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ConfigRepository private constructor(private val appContext: Context) {

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val localPrefs: SharedPreferences =
        appContext.getSharedPreferences("z10cam_local_store", Context.MODE_PRIVATE)

    @Volatile
    private var xposedService: XposedService? = null

    @Volatile
    private var remotePrefs: SharedPreferences? = null

    private val _cameraConfig = MutableStateFlow(loadCameraConfig())
    val cameraConfig: StateFlow<CameraConfig> = _cameraConfig.asStateFlow()

    private val _galleryConfig = MutableStateFlow(loadGalleryConfig())
    val galleryConfig: StateFlow<GalleryConfig> = _galleryConfig.asStateFlow()

    private val _gameCubeConfig = MutableStateFlow(loadGameCubeConfig())
    val gameCubeConfig: StateFlow<GameCubeConfig> = _gameCubeConfig.asStateFlow()

    private val _originConfig = MutableStateFlow(loadOriginConfig())
    val originConfig: StateFlow<OriginSystemConfig> = _originConfig.asStateFlow()

    private val _appPrefs = MutableStateFlow(loadAppPreferences())
    val appPrefs: StateFlow<AppPreferencesBundle> = _appPrefs.asStateFlow()

    private val _runtimeStatus = MutableStateFlow(inspectEnvironment(null))
    val runtimeStatus: StateFlow<XposedRuntimeStatus> = _runtimeStatus.asStateFlow()

    private val _telemetry = MutableStateFlow(loadTelemetry())
    val telemetry: StateFlow<HookTelemetryReport> = _telemetry.asStateFlow()

    private val _galleryTelemetry = MutableStateFlow(loadGalleryTelemetry())
    val galleryTelemetry: StateFlow<HookTelemetryReport> = _galleryTelemetry.asStateFlow()

    private var listenerRegistered = false

    fun initXposedService() {
        if (listenerRegistered) return
        listenerRegistered = true
        try {
            XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
                override fun onServiceBind(service: XposedService) {
                    xposedService = service
                    try {
                        remotePrefs = service.getRemotePreferences(Z10CamConstants.REMOTE_PREFS_GROUP)
                        pushCameraConfigToRemote(_cameraConfig.value)
                        pushGalleryConfigToRemote(_galleryConfig.value)
                        pushGameCubeConfigToRemote(_gameCubeConfig.value)
                        pushOriginConfigToRemote(_originConfig.value)
                        pushCustomLutToRemote(localPrefs.getString(Z10CamConstants.KEY_CUSTOM_LUT_PNG_B64, null))
                    } catch (t: Throwable) {
                        Log.w(Z10CamConstants.LOG_TAG, "RemotePrefs unavailable: ${t.message}")
                    }
                    _runtimeStatus.value = inspectEnvironment(service)
                }

                override fun onServiceDied(service: XposedService) {
                    xposedService = null
                    remotePrefs = null
                    _runtimeStatus.value = inspectEnvironment(null)
                }
            })
        } catch (t: Throwable) {
            Log.e(Z10CamConstants.LOG_TAG, "Failed to register XposedServiceHelper", t)
        }
    }

    fun refreshEnvironment() {
        _runtimeStatus.value = inspectEnvironment(xposedService)
        _telemetry.value = loadTelemetry()
        _galleryTelemetry.value = loadGalleryTelemetry()
    }

    fun updateCameraConfig(transform: (CameraConfig) -> CameraConfig) {
        val next = transform(_cameraConfig.value)
        _cameraConfig.value = next
        saveCameraConfigLocal(next)
        pushCameraConfigToRemote(next)
    }

    fun updateGalleryConfig(transform: (GalleryConfig) -> GalleryConfig) {
        val next = transform(_galleryConfig.value)
        _galleryConfig.value = next
        saveGalleryConfigLocal(next)
        pushGalleryConfigToRemote(next)
    }

    fun updateGameCubeConfig(transform: (GameCubeConfig) -> GameCubeConfig) {
        val next = transform(_gameCubeConfig.value)
        _gameCubeConfig.value = next
        saveGameCubeConfigLocal(next)
        pushGameCubeConfigToRemote(next)
    }

    fun upsertGameAppRule(rule: GameAppRule) {
        updateGameCubeConfig { cfg ->
            if (!rule.isAnyFeatureActive) {
                cfg.copy(rules = cfg.rules - rule.packageName)
            } else {
                cfg.copy(rules = cfg.rules + (rule.packageName to rule))
            }
        }
    }

    fun removeGameAppRule(packageName: String) {
        updateGameCubeConfig { cfg -> cfg.copy(rules = cfg.rules - packageName) }
    }

    fun updateOriginConfig(transform: (OriginSystemConfig) -> OriginSystemConfig) {
        val prev = _originConfig.value
        val next = transform(prev)
        _originConfig.value = next
        saveOriginConfigLocal(next)
        pushOriginConfigToRemote(next)
        if (prev.masterEnabled != next.masterEnabled ||
            prev.audioSpeakerBuffEnabled != next.audioSpeakerBuffEnabled ||
            prev.audioSpeakerProfile != next.audioSpeakerProfile ||
            prev.audioSpeakerCrossTalkSurround != next.audioSpeakerCrossTalkSurround ||
            prev.audioSpeakerDspPreset != next.audioSpeakerDspPreset
        ) {
            com.z10cam.core.audio.SpeakerDspEngine.applyFromConfig(appContext, next)
        }
    }

    fun applyGalleryPreset(preset: GalleryPreset) {
        val next = when (preset) {
            GalleryPreset.STOCK -> GalleryConfig.presetStock()
            GalleryPreset.FULL_UNLOCK -> GalleryConfig.presetFullUnlock()
        }
        updateGalleryConfig { next.copy(syncWatermarkDeviceName = it.syncWatermarkDeviceName) }
    }

    fun applyPreset(preset: CameraPreset) {
        val base = when (preset) {
            CameraPreset.STOCK -> CameraConfig.presetStock()
            CameraPreset.SAFE_BOOST -> CameraConfig.presetSafeBoost()
            CameraPreset.PRO_CREATOR -> CameraConfig.presetProCreator()
        }
        val cur = _cameraConfig.value
        updateCameraConfig {
            base.copy(
                safeModeResetNonce = cur.safeModeResetNonce,
                customLutName = cur.customLutName,
                customWatermarkDevice = cur.customWatermarkDevice,
                customWatermarkSlogan = cur.customWatermarkSlogan,
            )
        }
    }

    fun importCustomCubeLut(name: String, pngBase64: String) {
        localPrefs.edit().putString(Z10CamConstants.KEY_CUSTOM_LUT_PNG_B64, pngBase64).apply()
        pushCustomLutToRemote(pngBase64)
        updateCameraConfig {
            it.copy(
                leicaColorProfile = 6,
                customLutName = name,
            )
        }
    }

    fun clearCustomCubeLut() {
        localPrefs.edit().remove(Z10CamConstants.KEY_CUSTOM_LUT_PNG_B64).apply()
        pushCustomLutToRemote(null)
        updateCameraConfig {
            it.copy(
                customLutName = "",
                leicaColorProfile = if (it.leicaColorProfile == 6) 0 else it.leicaColorProfile,
            )
        }
    }

    private fun pushCustomLutToRemote(pngBase64: String?) {
        val prefs = remotePrefs ?: return
        runCatching {
            val editor = prefs.edit()
            if (pngBase64.isNullOrBlank()) {
                editor.remove(Z10CamConstants.KEY_CUSTOM_LUT_PNG_B64)
            } else {
                editor.putString(Z10CamConstants.KEY_CUSTOM_LUT_PNG_B64, pngBase64)
            }
            editor.apply()
        }.onFailure {
            Log.w(Z10CamConstants.LOG_TAG, "pushCustomLutToRemote failed: ${it.message}")
        }
    }

    fun resetSafeMode() {
        updateCameraConfig { it.copy(safeModeResetNonce = it.safeModeResetNonce + 1) }
        val updatedTelemetry = _telemetry.value.copy(safeModeActive = false, crashCount = 0)
        saveTelemetry(updatedTelemetry)
    }

    fun setRawOverride(override: FeatureOverrideValue?) {
        if (override == null) return
        val key = "${override.target}:${override.methodName}"
        updateCameraConfig { cfg ->
            cfg.copy(rawOverrides = cfg.rawOverrides + (key to override))
        }
    }

    fun removeRawOverride(key: String) {
        updateCameraConfig { cfg ->
            cfg.copy(rawOverrides = cfg.rawOverrides - key)
        }
    }

    fun clearAllRawOverrides() {
        updateCameraConfig { cfg -> cfg.copy(rawOverrides = emptyMap()) }
    }

    fun setUiEngine(engine: UiEngine) {
        updateAppPrefs { bundle ->
            if (bundle.uiEngine == engine) return@updateAppPrefs bundle
            // Ensure overlapping settings carry over seamlessly on engine switch too
            if (engine == UiEngine.MIUIX) {
                bundle.copy(
                    uiEngine = engine,
                    miuix = syncCouiSharedToMiuix(bundle.coui, bundle.miuix, bundle.sharedStudio),
                )
            } else {
                bundle.copy(
                    uiEngine = engine,
                    coui = syncMiuixSharedToCoui(bundle.miuix, bundle.coui, bundle.sharedStudio),
                )
            }
        }
    }

    fun setLanguage(language: AppLanguage) {
        updateAppPrefs { it.copy(language = language) }
    }

    fun setAppIcon(preset: AppIconPreset): Boolean {
        val ok = AppIconManager.applyIcon(appContext, preset)
        if (ok) {
            updateAppPrefs { it.copy(appIconId = preset.id) }
        }
        return ok
    }

    fun setCustomHomeTexts(title: String, subtitle: String) {
        updateAppPrefs {
            it.copy(
                customHomeTitle = title.trim().take(40),
                customHomeSubtitle = subtitle.trim().take(60),
            )
        }
    }

    fun dismissVivoToolNotice() {
        updateAppPrefs { it.copy(dismissedVivoToolNotice = true) }
    }

    fun setAutoCheckUpdate(enabled: Boolean) {
        updateAppPrefs { it.copy(autoCheckUpdate = enabled) }
    }

    fun setUpdateChannel(channel: String) {
        val normalized = if (channel == "NIGHTLY") "NIGHTLY" else "STABLE"
        updateAppPrefs { it.copy(updateChannel = normalized, skippedUpdateTag = "") }
    }

    fun setUseGhProxy(enabled: Boolean) {
        updateAppPrefs { it.copy(useGhProxy = enabled) }
    }

    fun setSkippedUpdateTag(tag: String) {
        updateAppPrefs { it.copy(skippedUpdateTag = tag.trim()) }
    }

    fun updateCouiAppearance(transform: (CouiAppearanceState) -> CouiAppearanceState) {
        updateAppPrefs { bundle ->
            val updatedCoui = transform(bundle.coui).copy(studio = bundle.sharedStudio)
            bundle.copy(
                coui = updatedCoui,
                miuix = syncCouiSharedToMiuix(updatedCoui, bundle.miuix, bundle.sharedStudio),
            )
        }
    }

    fun updateMiuixAppearance(transform: (MiuixAppearanceState) -> MiuixAppearanceState) {
        updateAppPrefs { bundle ->
            val updatedMiuix = transform(bundle.miuix).copy(studio = bundle.sharedStudio)
            bundle.copy(
                miuix = updatedMiuix,
                coui = syncMiuixSharedToCoui(updatedMiuix, bundle.coui, bundle.sharedStudio),
            )
        }
    }

    private fun syncCouiSharedToMiuix(
        src: CouiAppearanceState,
        dst: MiuixAppearanceState,
        studio: StudioCustomization,
    ): MiuixAppearanceState {
        val mappedNavStyle = when (src.floatingNavigationBarStyle) {
            1 -> 2 // iOS Liquid Glass <-> iOS Liquid Glass
            else -> if (dst.floatingNavigationBarStyle == 1) 1 else 0 // Keep HyperOS Glass if user chose it, else Floating Frosted
        }
        return dst.copy(
            colorMode = src.colorMode,
            seedIndex = src.seedIndex,
            paletteStyle = src.paletteStyle,
            colorSpec = src.colorSpec,
            showFPSMonitor = src.showFPSMonitor,
            showTopAppBar = src.showTopAppBar,
            showNavigationBar = src.showNavigationBar,
            useFloatingNavigationBar = src.useFloatingNavigationBar,
            floatingNavigationBarPosition = src.floatingNavigationBarPosition,
            floatingNavigationBarStyle = mappedNavStyle,
            showFloatingActionButton = src.showFloatingActionButton,
            floatingActionButtonPosition = src.floatingActionButtonPosition,
            enablePageUserScroll = src.enablePageUserScroll,
            enableScrollEndHaptic = src.enableScrollEndHaptic,
            enablePredictiveBack = src.enablePredictiveBack,
            enableSquircle = src.enableSquircle,
            enableBlur = src.enableBlur,
            densityScale = src.densityScale,
            studio = studio,
        )
    }

    private fun syncMiuixSharedToCoui(
        src: MiuixAppearanceState,
        dst: CouiAppearanceState,
        studio: StudioCustomization,
    ): CouiAppearanceState {
        val mappedNavStyle = when (src.floatingNavigationBarStyle) {
            2 -> 1 // iOS Liquid Glass <-> iOS Liquid Glass
            else -> 0 // Floating Frosted / HyperOS Glass -> COUI Floating Frosted
        }
        return dst.copy(
            colorMode = src.colorMode,
            seedIndex = src.seedIndex,
            paletteStyle = src.paletteStyle,
            colorSpec = src.colorSpec,
            showFPSMonitor = src.showFPSMonitor,
            showTopAppBar = src.showTopAppBar,
            showNavigationBar = src.showNavigationBar,
            useFloatingNavigationBar = src.useFloatingNavigationBar,
            floatingNavigationBarPosition = src.floatingNavigationBarPosition,
            floatingNavigationBarStyle = mappedNavStyle,
            showFloatingActionButton = src.showFloatingActionButton,
            floatingActionButtonPosition = src.floatingActionButtonPosition,
            enablePageUserScroll = src.enablePageUserScroll,
            enableScrollEndHaptic = src.enableScrollEndHaptic,
            enablePredictiveBack = src.enablePredictiveBack,
            enableSquircle = src.enableSquircle,
            enableBlur = src.enableBlur,
            densityScale = src.densityScale,
            studio = studio,
        )
    }

    fun updateSharedStudio(transform: (StudioCustomization) -> StudioCustomization) {
        updateAppPrefs { bundle ->
            val updated = transform(bundle.sharedStudio)
            bundle.copy(
                sharedStudio = updated,
                coui = bundle.coui.copy(studio = updated),
                miuix = bundle.miuix.copy(studio = updated),
            )
        }
    }

    fun updateCouiStudio(transform: (StudioCustomization) -> StudioCustomization) = updateSharedStudio(transform)

    fun updateMiuixStudio(transform: (StudioCustomization) -> StudioCustomization) = updateSharedStudio(transform)

    fun resetCouiAppearance() {
        updateAppPrefs { it.copy(coui = CouiAppearanceState(studio = it.sharedStudio)) }
    }

    fun resetMiuixAppearance() {
        updateAppPrefs { it.copy(miuix = MiuixAppearanceState(studio = it.sharedStudio)) }
    }

    fun clearAllAppearanceAndMedia() {
        MediaBackdropStore.clearAllMedia(appContext)
        AppIconManager.applyIcon(appContext, AppIconPreset.ARYA)
        updateAppPrefs {
            it.copy(
                appIconId = AppIconPreset.ARYA.id,
                customHomeTitle = "",
                customHomeSubtitle = "",
                sharedStudio = StudioCustomization(),
                coui = CouiAppearanceState(),
                miuix = MiuixAppearanceState(),
            )
        }
    }

    fun exportLocalThemeJson(): String {
        val cur = _appPrefs.value
        val pkg = LocalThemePackage(
            formatVersion = 2,
            engine = cur.uiEngine,
            customHomeTitle = cur.customHomeTitle,
            customHomeSubtitle = cur.customHomeSubtitle,
            sharedStudio = cur.sharedStudio,
            coui = cur.coui,
            miuix = cur.miuix,
        )
        return json.encodeToString(pkg)
    }

    fun importLocalThemeJson(rawJson: String): Result<LocalThemePackage> = runCatching {
        val pkg = json.decodeFromString<LocalThemePackage>(rawJson.trim())
        val effectiveStudio = pickEffectiveStudio(pkg.sharedStudio, pkg.coui.studio, pkg.miuix.studio, pkg.engine)
        updateAppPrefs {
            it.copy(
                customHomeTitle = pkg.customHomeTitle,
                customHomeSubtitle = pkg.customHomeSubtitle,
                sharedStudio = effectiveStudio,
                coui = pkg.coui.copy(studio = effectiveStudio),
                miuix = pkg.miuix.copy(studio = effectiveStudio),
            )
        }
        pkg
    }

    fun exportBackupJson(): String {
        val payload = FullBackupPayload(
            schemaVersion = 5,
            deviceModel = "${Build.PRODUCT} (${Build.MODEL})",
            cameraConfig = _cameraConfig.value,
            galleryConfig = _galleryConfig.value,
            gameCubeConfig = _gameCubeConfig.value,
            originConfig = _originConfig.value,
            appPreferences = _appPrefs.value,
        )
        return json.encodeToString(payload)
    }

    fun importBackupJson(rawJson: String): Result<FullBackupPayload> = runCatching {
        val trimmed = rawJson.trim()
        // Accept either FullBackupPayload or plain CameraConfig JSON
        val payload = runCatching {
            json.decodeFromString<FullBackupPayload>(trimmed)
        }.getOrElse {
            val camOnly = json.decodeFromString<CameraConfig>(trimmed)
            FullBackupPayload(
                cameraConfig = camOnly,
                galleryConfig = _galleryConfig.value,
                gameCubeConfig = _gameCubeConfig.value,
                originConfig = _originConfig.value,
                appPreferences = _appPrefs.value,
            )
        }
        _cameraConfig.value = payload.cameraConfig
        saveCameraConfigLocal(payload.cameraConfig)
        pushCameraConfigToRemote(payload.cameraConfig)
        _galleryConfig.value = payload.galleryConfig
        saveGalleryConfigLocal(payload.galleryConfig)
        pushGalleryConfigToRemote(payload.galleryConfig)
        _gameCubeConfig.value = payload.gameCubeConfig
        saveGameCubeConfigLocal(payload.gameCubeConfig)
        pushGameCubeConfigToRemote(payload.gameCubeConfig)
        _originConfig.value = payload.originConfig
        saveOriginConfigLocal(payload.originConfig)
        pushOriginConfigToRemote(payload.originConfig)
        _appPrefs.value = payload.appPreferences
        saveAppPreferences(payload.appPreferences)
        payload
    }

    fun saveTelemetryFromProvider(rawJson: String) {
        runCatching {
            val report = json.decodeFromString<HookTelemetryReport>(rawJson)
            if (report.targetPackage == Z10CamConstants.GALLERY_PACKAGE) {
                saveGalleryTelemetry(report)
            } else {
                saveTelemetry(report)
            }
        }.onFailure {
            Log.w(Z10CamConstants.LOG_TAG, "Failed to parse telemetry: ${it.message}")
        }
    }

    fun clearTelemetryLogs() {
        val cleared = _telemetry.value.copy(logs = emptyList())
        saveTelemetry(cleared)
    }

    fun clearGalleryTelemetryLogs() {
        val cleared = _galleryTelemetry.value.copy(logs = emptyList())
        saveGalleryTelemetry(cleared)
    }

    private fun saveTelemetry(report: HookTelemetryReport) {
        _telemetry.value = report
        localPrefs.edit().putString(KEY_TELEMETRY_JSON, json.encodeToString(report)).apply()
    }

    private fun loadTelemetry(): HookTelemetryReport {
        val raw = localPrefs.getString(KEY_TELEMETRY_JSON, null) ?: return HookTelemetryReport()
        return runCatching { json.decodeFromString<HookTelemetryReport>(raw) }
            .getOrDefault(HookTelemetryReport())
    }

    private fun saveGalleryTelemetry(report: HookTelemetryReport) {
        _galleryTelemetry.value = report
        localPrefs.edit().putString(KEY_GALLERY_TELEMETRY_JSON, json.encodeToString(report)).apply()
    }

    private fun loadGalleryTelemetry(): HookTelemetryReport {
        val raw = localPrefs.getString(KEY_GALLERY_TELEMETRY_JSON, null)
            ?: return HookTelemetryReport(targetPackage = Z10CamConstants.GALLERY_PACKAGE)
        return runCatching { json.decodeFromString<HookTelemetryReport>(raw) }
            .getOrDefault(HookTelemetryReport(targetPackage = Z10CamConstants.GALLERY_PACKAGE))
    }

    private fun updateAppPrefs(transform: (AppPreferencesBundle) -> AppPreferencesBundle) {
        val next = transform(_appPrefs.value)
        _appPrefs.value = next
        saveAppPreferences(next)
    }

    private fun loadCameraConfig(): CameraConfig {
        val raw = localPrefs.getString(Z10CamConstants.KEY_CAMERA_CONFIG_JSON, null)
            ?: return CameraConfig()
        return runCatching { json.decodeFromString<CameraConfig>(raw) }
            .getOrDefault(CameraConfig())
    }

    private fun saveCameraConfigLocal(config: CameraConfig) {
        localPrefs.edit()
            .putString(Z10CamConstants.KEY_CAMERA_CONFIG_JSON, json.encodeToString(config))
            .apply()
    }

    private fun pushCameraConfigToRemote(config: CameraConfig) {
        val prefs = remotePrefs ?: return
        runCatching {
            prefs.edit()
                .putString(Z10CamConstants.KEY_CAMERA_CONFIG_JSON, json.encodeToString(config))
                .apply()
        }.onFailure {
            Log.w(Z10CamConstants.LOG_TAG, "pushCameraConfigToRemote failed: ${it.message}")
        }
    }

    private fun loadGalleryConfig(): GalleryConfig {
        val raw = localPrefs.getString(Z10CamConstants.KEY_GALLERY_CONFIG_JSON, null)
            ?: return GalleryConfig()
        return runCatching { json.decodeFromString<GalleryConfig>(raw) }
            .getOrDefault(GalleryConfig())
    }

    private fun saveGalleryConfigLocal(config: GalleryConfig) {
        localPrefs.edit()
            .putString(Z10CamConstants.KEY_GALLERY_CONFIG_JSON, json.encodeToString(config))
            .apply()
    }

    private fun pushGalleryConfigToRemote(config: GalleryConfig) {
        val prefs = remotePrefs ?: return
        runCatching {
            prefs.edit()
                .putString(Z10CamConstants.KEY_GALLERY_CONFIG_JSON, json.encodeToString(config))
                .apply()
        }.onFailure {
            Log.w(Z10CamConstants.LOG_TAG, "pushGalleryConfigToRemote failed: ${it.message}")
        }
    }

    private fun loadGameCubeConfig(): GameCubeConfig {
        val raw = localPrefs.getString(Z10CamConstants.KEY_GAMECUBE_CONFIG_JSON, null)
            ?: return GameCubeConfig()
        return runCatching { json.decodeFromString<GameCubeConfig>(raw) }
            .getOrDefault(GameCubeConfig())
    }

    private fun saveGameCubeConfigLocal(config: GameCubeConfig) {
        localPrefs.edit()
            .putString(Z10CamConstants.KEY_GAMECUBE_CONFIG_JSON, json.encodeToString(config))
            .apply()
    }

    private fun pushGameCubeConfigToRemote(config: GameCubeConfig) {
        val prefs = remotePrefs ?: return
        runCatching {
            prefs.edit()
                .putString(Z10CamConstants.KEY_GAMECUBE_CONFIG_JSON, json.encodeToString(config))
                .apply()
        }.onFailure {
            Log.w(Z10CamConstants.LOG_TAG, "pushGameCubeConfigToRemote failed: ${it.message}")
        }
    }

    private fun loadOriginConfig(): OriginSystemConfig {
        val raw = localPrefs.getString(Z10CamConstants.KEY_ORIGIN_CONFIG_JSON, null)
            ?: return OriginSystemConfig()
        return runCatching { json.decodeFromString<OriginSystemConfig>(raw) }
            .getOrDefault(OriginSystemConfig())
    }

    private fun saveOriginConfigLocal(config: OriginSystemConfig) {
        localPrefs.edit()
            .putString(Z10CamConstants.KEY_ORIGIN_CONFIG_JSON, json.encodeToString(config))
            .apply()
    }

    private fun pushOriginConfigToRemote(config: OriginSystemConfig) {
        val prefs = remotePrefs ?: return
        runCatching {
            prefs.edit()
                .putString(Z10CamConstants.KEY_ORIGIN_CONFIG_JSON, json.encodeToString(config))
                .apply()
        }.onFailure {
            Log.w(Z10CamConstants.LOG_TAG, "pushOriginConfigToRemote failed: ${it.message}")
        }
    }

    private fun loadAppPreferences(): AppPreferencesBundle {
        val raw = localPrefs.getString(KEY_APP_PREFS_JSON, null)
            ?: return AppPreferencesBundle().also {
                localPrefs.edit().putInt(KEY_UI_MIGRATION_VER, CURRENT_UI_MIGRATION_VER).apply()
            }
        val loaded = runCatching { json.decodeFromString<AppPreferencesBundle>(raw) }
            .getOrDefault(AppPreferencesBundle())
        val migratedVer = localPrefs.getInt(KEY_UI_MIGRATION_VER, 1)
        if (migratedVer < CURRENT_UI_MIGRATION_VER) {
            val baseStudio = pickEffectiveStudio(
                loaded.sharedStudio,
                loaded.coui.studio,
                loaded.miuix.studio,
                loaded.uiEngine,
            )
            val unifiedStudio = if (migratedVer < 4) {
                baseStudio.copy(keepScreenOn = true)
            } else {
                baseStudio
            }
            val upgraded = loaded.copy(
                sharedStudio = unifiedStudio,
                coui = loaded.coui.copy(
                    useFloatingNavigationBar = if (migratedVer < 2) true else loaded.coui.useFloatingNavigationBar,
                    floatingNavigationBarStyle = if (migratedVer < 2) 1 else loaded.coui.floatingNavigationBarStyle,
                    showFloatingActionButton = if (migratedVer < 2) false else loaded.coui.showFloatingActionButton,
                    showFloatingToolbar = if (migratedVer < 2) false else loaded.coui.showFloatingToolbar,
                    enableBlur = true,
                    studio = unifiedStudio,
                ),
                miuix = loaded.miuix.copy(
                    useFloatingNavigationBar = if (migratedVer < 2) true else loaded.miuix.useFloatingNavigationBar,
                    floatingNavigationBarStyle = if (migratedVer < 2) 2 else loaded.miuix.floatingNavigationBarStyle,
                    showFloatingActionButton = if (migratedVer < 2) false else loaded.miuix.showFloatingActionButton,
                    showFloatingToolbar = if (migratedVer < 2) false else loaded.miuix.showFloatingToolbar,
                    enableBlur = true,
                    studio = unifiedStudio,
                ),
            )
            saveAppPreferences(upgraded)
            localPrefs.edit().putInt(KEY_UI_MIGRATION_VER, CURRENT_UI_MIGRATION_VER).apply()
            return upgraded
        }
        // Always keep coui.studio and miuix.studio synced with sharedStudio
        val unified = loaded.sharedStudio
        return if (loaded.coui.studio != unified || loaded.miuix.studio != unified) {
            loaded.copy(
                coui = loaded.coui.copy(studio = unified),
                miuix = loaded.miuix.copy(studio = unified),
            )
        } else {
            loaded
        }
    }

    private fun pickEffectiveStudio(
        shared: StudioCustomization,
        couiStudio: StudioCustomization,
        miuixStudio: StudioCustomization,
        engine: UiEngine,
    ): StudioCustomization {
        val defaultStudio = StudioCustomization()
        if (shared != defaultStudio) return shared
        val preferred = if (engine == UiEngine.COUI) couiStudio else miuixStudio
        val fallback = if (engine == UiEngine.COUI) miuixStudio else couiStudio
        return when {
            preferred != defaultStudio -> preferred
            fallback != defaultStudio -> fallback
            else -> shared
        }
    }

    private fun saveAppPreferences(bundle: AppPreferencesBundle) {
        localPrefs.edit()
            .putString(KEY_APP_PREFS_JSON, json.encodeToString(bundle))
            .apply()
    }

    private fun inspectEnvironment(service: XposedService?): XposedRuntimeStatus {
        val pm = appContext.packageManager
        var camInstalled = false
        var camVerName = ""
        var camVerCode = 0L
        runCatching {
            val info = pm.getPackageInfo(Z10CamConstants.CAMERA_PACKAGE, 0)
            camInstalled = true
            camVerName = info.versionName ?: ""
            camVerCode = info.longVersionCode
        }
        var galleryInstalled = false
        var galleryVerName = ""
        var galleryVerCode = 0L
        runCatching {
            val info = pm.getPackageInfo(Z10CamConstants.GALLERY_PACKAGE, 0)
            galleryInstalled = true
            galleryVerName = info.versionName ?: ""
            galleryVerCode = info.longVersionCode
        }
        val vivoToolInstalled = runCatching {
            pm.getPackageInfo(Z10CamConstants.VIVO_TOOL_PACKAGE, 0)
            true
        }.getOrDefault(false)

        val scope = runCatching { service?.scope ?: emptyList() }.getOrDefault(emptyList())
        return XposedRuntimeStatus(
            serviceBound = service != null,
            frameworkName = runCatching { service?.frameworkName ?: "" }.getOrDefault(""),
            frameworkVersion = runCatching { service?.frameworkVersion ?: "" }.getOrDefault(""),
            apiVersion = runCatching { service?.apiVersion ?: 0 }.getOrDefault(0),
            cameraInScope = scope.contains(Z10CamConstants.CAMERA_PACKAGE),
            cameraInstalled = camInstalled,
            cameraVersionName = camVerName,
            cameraVersionCode = camVerCode,
            galleryInScope = scope.contains(Z10CamConstants.GALLERY_PACKAGE),
            galleryInstalled = galleryInstalled,
            galleryVersionName = galleryVerName,
            galleryVersionCode = galleryVerCode,
            gameCubeInScope = scope.contains(Z10CamConstants.GAMECUBE_PACKAGE),
            gameWatchInScope = scope.contains(Z10CamConstants.GAMEWATCH_PACKAGE),
            pemInScope = scope.contains(Z10CamConstants.PEM_PACKAGE),
            androidInScope = scope.contains(Z10CamConstants.SYSTEM_FRAMEWORK_PACKAGE) || scope.contains("system"),
            systemUiInScope = scope.contains(Z10CamConstants.SYSTEMUI_PACKAGE),
            musicWidgetInScope = scope.contains(Z10CamConstants.MUSIC_WIDGET_PACKAGE),
            launcherInScope = scope.contains(Z10CamConstants.LAUNCHER_PACKAGE),
            settingsInScope = scope.contains(Z10CamConstants.SETTINGS_PACKAGE),
            googleInScope = scope.contains(Z10CamConstants.GOOGLE_APP_PACKAGE),
            videoEditorInScope = scope.contains(Z10CamConstants.VIDEO_EDITOR_PACKAGE),
            audioFxInScope = scope.contains(Z10CamConstants.AUDIO_FX_PACKAGE),
            soundRecorderInScope = scope.contains(Z10CamConstants.SOUND_RECORDER_PACKAGE),
            activeScopeCount = scope.size,
            vivoToolInstalled = vivoToolInstalled,
            deviceProduct = Build.PRODUCT,
            deviceModel = Build.MODEL,
        )
    }

    companion object {
        private const val KEY_APP_PREFS_JSON = "app_prefs_json"
        private const val KEY_TELEMETRY_JSON = "last_telemetry_json"
        private const val KEY_GALLERY_TELEMETRY_JSON = "last_gallery_telemetry_json"
        private const val KEY_UI_MIGRATION_VER = "ui_migration_ver"
        private const val CURRENT_UI_MIGRATION_VER = 4

        @Volatile
        private var instance: ConfigRepository? = null

        fun getInstance(context: Context): ConfigRepository {
            return instance ?: synchronized(this) {
                instance ?: ConfigRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
