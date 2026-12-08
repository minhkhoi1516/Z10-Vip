package com.z10cam.hooks.origin.rom

import android.media.AudioManager
import android.os.IBinder
import android.util.Log
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Verified PD2453 AudioFX, Dual-SmartPA (`AW87565`) Speaker DSP, System Audio & Sound Recorder unlocks
 * (`com.vivo.audiofx`, `com.android.settings`, `com.android.bbksoundrecorder`, `android`):
 *
 * 1. `audioUniversalSpatialEq` -> Real `/vendor/lib64/soundfx/libvafx_*.so` VAFX EQ & Spatial Audio
 *                                 unlocked for any Bluetooth / USB-C headset (`persist.vivo.audio.feature.vafx_eq.enable`)
 * 2. `audioBtNoResample`       -> `persist.vivo.audio.feature.bluetooth.noresample.enable`
 * 3. `audioMultiFocusFloating` -> `persist.vivo.audio.feature.vivo_multi_audio_focus.task_window.enable`
 * 4. `recorderVoipAndAiUnlock` -> `persist.vivo.audio.feature.bbksoundrecorder_voip_switch` + AI LLM unlock
 * 5. `audioSpeakerBuffEnabled` -> Real PD2453 Dual-Speaker DSP unlock (runs cleanly alongside stock
 *                                 Audio Super Resolution `audio_restoration_state=true`):
 *                                 - Unlocks Super Audio Master Mode (`vivo_master_mode_config=1`)
 *                                 - Enables Cross-Talk 3D Surround widening (`vafx_stereospkr_set_cc_en=1`)
 *                                 - Enforces chosen Super Audio speaker profile (`vafx_stereospkr_set_idx`)
 *                                 - Unlocks SmartPA-safe Speaker Boost (`spkboost_exist` / `support_music_spkbvm_case`)
 *
 * Strictly NO fake Dolby Atmos or Hi-Fi DAC toggles (hardware-absent on PD2453).
 * All toggles default to `false` and run in `PROTECTIVE` mode.
 */
object AudioAndRecorderUnlockHook {

    private val systemServerHooked = AtomicBoolean(false)
    private val audioFxHooked = AtomicBoolean(false)
    private val settingsHooked = AtomicBoolean(false)
    private val recorderHooked = AtomicBoolean(false)

    private val CC_EN_ZERO_REGEX = Regex("vafx_stereospkr_set_cc_en=0")
    private val SPKR_IDX_REGEX = Regex("vafx_stereospkr_set_idx=\\d+")

    fun hookSystemServer(module: XposedModule, classLoader: ClassLoader) {
        if (!systemServerHooked.compareAndSet(false, true)) return
        installAudioSystemPropertiesHook(module, classLoader, "system_server")
        installSpeakerAudioParamsHooks(module, classLoader, "system_server")
    }

    fun hookSettings(module: XposedModule, classLoader: ClassLoader) {
        if (!settingsHooked.compareAndSet(false, true)) return
        installAudioSystemPropertiesHook(module, classLoader, "com.android.settings")
        installSpeakerAudioParamsHooks(module, classLoader, "com.android.settings")
    }

    fun hookAudioFx(module: XposedModule, classLoader: ClassLoader) {
        if (!audioFxHooked.compareAndSet(false, true)) return
        installAudioSystemPropertiesHook(module, classLoader, "com.vivo.audiofx")
        installSpeakerAudioParamsHooks(module, classLoader, "com.vivo.audiofx")

        // Lift Spatializer.isAvailableForDevice restriction on non-Vivo Bluetooth headsets if present
        runCatching {
            val spatializerCls = Class.forName("android.media.Spatializer", false, classLoader)
            spatializerCls.declaredMethods
                .filter { it.name == "isAvailableForDevice" && it.returnType == Boolean::class.javaPrimitiveType }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val cfg = OriginConfigHolder.current()
                        if (cfg.audioUniversalSpatialEq) {
                            return@intercept true
                        }
                        chain.proceed()
                    }
                }
        }
        module.log(Log.INFO, OriginLiveConfig.TAG, "[AudioUnlock] Hooks installed in com.vivo.audiofx")
    }

    fun hookSoundRecorder(module: XposedModule, classLoader: ClassLoader) {
        if (!recorderHooked.compareAndSet(false, true)) return
        installAudioSystemPropertiesHook(module, classLoader, "com.android.bbksoundrecorder")
        module.log(Log.INFO, OriginLiveConfig.TAG, "[RecorderUnlock] Hooks installed in com.android.bbksoundrecorder")
    }

    private fun installSpeakerAudioParamsHooks(module: XposedModule, classLoader: ClassLoader, tag: String) {
        // 1. AudioManager.getParameters(String) -> VAFX EQ + Super Audio Master Mode + SmartPA Speaker Boost
        runCatching {
            val getParams = AudioManager::class.java.getDeclaredMethod("getParameters", String::class.java)
            module.hook(getParams).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                val cfg = OriginConfigHolder.current()
                val res = chain.proceed() as? String
                val keys = chain.getArg(0) as? String ?: return@intercept res

                if (cfg.audioSpeakerBuffEnabled) {
                    if (keys.contains("vivo_master_mode_config", ignoreCase = true) &&
                        (res.isNullOrBlank() || !res.contains("=1"))
                    ) {
                        return@intercept "vivo_master_mode_config=1"
                    }
                    if (cfg.audioSpeakerBoostUnlock) {
                        if (keys.contains("spkboost_exist", ignoreCase = true) &&
                            (res.isNullOrBlank() || res.contains("no", ignoreCase = true) || res.endsWith("=0"))
                        ) {
                            return@intercept if (keys == "spkboost_exist") "spkboost_exist=yes" else "yes"
                        }
                        if (keys.contains("support_music_spkbvm_case", ignoreCase = true) &&
                            (res.isNullOrBlank() || res.contains("false", ignoreCase = true) || res.endsWith("=0"))
                        ) {
                            return@intercept "support_music_spkbvm_case=true"
                        }
                    }
                }

                if (cfg.audioUniversalSpatialEq) {
                    when {
                        keys.contains("vafx_eq", ignoreCase = true) &&
                            (res.isNullOrBlank() || res.endsWith("=0") || res.endsWith("=false")) ->
                            return@intercept "vafx_eq_enabled=1"
                        keys.contains("vivo_earphone_uuid", ignoreCase = true) &&
                            (res.isNullOrBlank() || res.endsWith("=0") || res.endsWith("=false")) ->
                            return@intercept "vivo_earphone_uuid=1"
                    }
                }
                res
            }
        }

        // 2. AudioFeatures.setAudioFeature(String, IBinder) -> Keep Cross-Talk 3D Surround (`cc_en=1`) & Speaker Profile sticky
        if (tag == "com.vivo.audiofx" || tag == "system_server") {
            runCatching {
                val afCls = Class.forName("android.media.AudioFeatures", false, classLoader)
                afCls.declaredMethods
                    .filter {
                        it.name == "setAudioFeature" &&
                            it.parameterCount >= 1 &&
                            it.parameterTypes[0] == String::class.java
                    }
                    .forEach { m ->
                        m.isAccessible = true
                        module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                            val raw = chain.getArg(0) as? String
                            val rewritten = rewriteSpeakerStereoFeatureParam(raw)
                            if (rewritten != null && rewritten !== raw) {
                                val args = Array<Any?>(m.parameterCount) { idx ->
                                    if (idx == 0) rewritten else chain.getArg(idx)
                                }
                                return@intercept chain.proceed(args)
                            }
                            chain.proceed()
                        }
                    }
            }

            // Also intercept AudioManager.setParameters(String) when vafx_stereospkr_* keys are passed directly
            runCatching {
                val setParams = AudioManager::class.java.getDeclaredMethod("setParameters", String::class.java)
                module.hook(setParams).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val raw = chain.getArg(0) as? String
                    val rewritten = rewriteSpeakerStereoFeatureParam(raw)
                    if (rewritten != null && rewritten !== raw) {
                        return@intercept chain.proceed(arrayOf(rewritten))
                    }
                    chain.proceed()
                }
            }
        }
    }

    private fun rewriteSpeakerStereoFeatureParam(raw: String?): String? {
        if (raw.isNullOrEmpty() || !raw.contains("vafx_stereospkr_")) return raw
        val cfg = OriginConfigHolder.current()
        if (!cfg.audioSpeakerBuffEnabled) return raw

        var out = raw
        if (cfg.audioSpeakerCrossTalkSurround) {
            out = if (out.contains("vafx_stereospkr_set_cc_en=")) {
                CC_EN_ZERO_REGEX.replace(out, "vafx_stereospkr_set_cc_en=1")
            } else if (out.contains("vafx_stereospkr_set_switch=1") || out.contains("vafx_stereospkr_set_idx=")) {
                val sep = if (out.endsWith(";")) "" else ";"
                "${out}${sep}vafx_stereospkr_set_cc_en=1;"
            } else {
                out
            }
        }
        if (cfg.audioSpeakerProfile > 0 && out.contains("vafx_stereospkr_set_idx=")) {
            out = SPKR_IDX_REGEX.replace(out, "vafx_stereospkr_set_idx=${cfg.speakerVafxIdx()}")
        }
        return out
    }

    private fun installAudioSystemPropertiesHook(module: XposedModule, classLoader: ClassLoader, tag: String) {
        val spClass = runCatching { Class.forName("android.os.SystemProperties", false, classLoader) }.getOrNull()
            ?: return

        fun overrideValue(key: String?): Boolean? {
            if (key == null) return null
            val cfg = OriginConfigHolder.current()
            if (cfg.audioUniversalSpatialEq && key == "persist.vivo.audio.feature.vafx_eq.enable") {
                return true
            }
            if (cfg.audioBtNoResample && key == "persist.vivo.audio.feature.bluetooth.noresample.enable") {
                return true
            }
            if (cfg.audioMultiFocusFloating && key == "persist.vivo.audio.feature.vivo_multi_audio_focus.task_window.enable") {
                return true
            }
            if (cfg.audioSpeakerBuffEnabled && cfg.audioSpeakerBoostUnlock &&
                key == "persist.vivo.audio.feature.big_volume_ui_issue_resolution.enable"
            ) {
                return true
            }
            if (cfg.recorderVoipAndAiUnlock) {
                when (key) {
                    "persist.vivo.audio.feature.bbksoundrecorder_voip_switch",
                    "persist.vivo.audio.feature.voip_bbkrecord.enable",
                    "persist.vivo.audio.feature.soundrecord_enhan.enable",
                    "persist.vivo.audio.feature.support_lea_lossless_record.enable",
                    -> return true
                    "ro.vendor.vivo.software.ai.llm.disable" -> return false
                }
            }
            return null
        }

        runCatching {
            val get1 = spClass.getDeclaredMethod("get", String::class.java)
            module.hook(get1).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                val v = overrideValue(chain.getArg(0) as? String)
                if (v != null) return@intercept v.toString()
                chain.proceed()
            }
        }
        runCatching {
            val get2 = spClass.getDeclaredMethod("get", String::class.java, String::class.java)
            module.hook(get2).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                val key = chain.getArg(0) as? String
                val def = chain.getArg(1) as? String
                val v = overrideValue(key)
                if (v != null) {
                    val numStyle = def == "0" || def == "1"
                    return@intercept if (numStyle) (if (v) "1" else "0") else v.toString()
                }
                chain.proceed()
            }
        }
        runCatching {
            val getBool = spClass.getDeclaredMethod("getBoolean", String::class.java, Boolean::class.javaPrimitiveType)
            module.hook(getBool).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                val v = overrideValue(chain.getArg(0) as? String)
                if (v != null) return@intercept v
                chain.proceed()
            }
        }
        runCatching {
            val getInt = spClass.getDeclaredMethod("getInt", String::class.java, Int::class.javaPrimitiveType)
            module.hook(getInt).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                val v = overrideValue(chain.getArg(0) as? String)
                if (v != null) return@intercept if (v) 1 else 0
                chain.proceed()
            }
        }
        module.log(Log.INFO, OriginLiveConfig.TAG, "[AudioRecorderProps] Hooked SystemProperties in $tag")
    }
}
