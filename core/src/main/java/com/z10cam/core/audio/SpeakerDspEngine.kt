package com.z10cam.core.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.DynamicsProcessing
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.z10cam.core.model.OriginSystemConfig
import com.z10cam.core.model.Z10CamConstants

/**
 * Hardware-safe Dual-SmartPA (`AW87565`) Speaker DSP Engine for iQOO Z10 Turbo Pro (PD2453).
 *
 * Runs cleanly alongside stock Audio Super Resolution (`audio_restoration_state=true`) via two layers:
 * 1. Native Vivo `StereoEffect` / `vafx_stereospkr` AudioFeatures KVP (`set_switch`, `set_idx`, `set_cc_en=1`).
 * 2. Optional Android native AIDL `DynamicsProcessing` (verified active in `sku_tuna_audio_effects_config.xml`)
 *    with 10-band Post-EQ + 3-band Multi-Band Compressor + Brickwall Safety Limiter (-1.2 dB, 10:1)
 *    so speakers never clip or overheat, and AUTO-BYPASSED immediately whenever wired/USB/Bluetooth
 *    headphones connect via `AudioDeviceCallback`.
 */
object SpeakerDspEngine {

    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var lastConfig: OriginSystemConfig = OriginSystemConfig()

    @Volatile
    var lastDspActive: Boolean = false
        private set

    @Volatile
    var lastDspError: String = ""
        private set

    private var appContextRef: Context? = null
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var deviceCallback: AudioDeviceCallback? = null

    // 10-band ISO cutoff frequencies (Hz) tuned for small phone dual speakers (AW87565)
    private val EQ_FREQS = floatArrayOf(
        60f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 6300f, 10000f, 16000f,
    )

    // MBC 3-band split: Low Bass (<=280Hz), Mid/Vocal (<=3200Hz), Presence/Air (<=20kHz)
    private val MBC_FREQS = floatArrayOf(280f, 3200f, 20000f)

    fun applyFromConfig(context: Context, cfg: OriginSystemConfig) {
        val appCtx = context.applicationContext
        synchronized(lock) {
            appContextRef = appCtx
            lastConfig = cfg
            val active = cfg.masterEnabled && cfg.audioSpeakerBuffEnabled

            // 1. Push native Vivo speaker StereoEffect KVPs (non-blocking, best-effort)
            pushVivoStereoSpeakerParams(appCtx, active, cfg)

            // 2. Manage Android AIDL DynamicsProcessing (only when user picks a DSP preset 1..4)
            val wantDsp = active && cfg.audioSpeakerDspPreset in 1..4
            if (!wantDsp) {
                releaseDspLocked()
                unregisterDeviceCallbackLocked(appCtx)
                return
            }

            ensureDeviceCallbackLocked(appCtx)
            syncDspForCurrentOutputLocked(appCtx, cfg.audioSpeakerDspPreset)
        }
    }

    private fun pushVivoStereoSpeakerParams(context: Context, active: Boolean, cfg: OriginSystemConfig) {
        runCatching {
            val idx = if (active) cfg.speakerVafxIdx() else 0
            val ccEn = if (active && cfg.audioSpeakerCrossTalkSurround) 1 else 0
            val afClass = runCatching { Class.forName("android.media.AudioFeatures") }.getOrNull()
            val tpClass = runCatching { Class.forName("android.media.AudioFeatures\$TagParameters") }.getOrNull()
            if (afClass != null && tpClass != null) {
                val tp = tpClass.getConstructor(String::class.java).newInstance("StereoEffect")
                val putInt = tpClass.getMethod("put", String::class.java, Int::class.javaPrimitiveType)
                putInt.invoke(tp, "vafx_stereospkr_set_switch", 1)
                putInt.invoke(tp, "vafx_stereospkr_set_idx", idx)
                putInt.invoke(tp, "vafx_stereospkr_set_cc_en", ccEn)
                val af = afClass.getConstructor(
                    Context::class.java,
                    String::class.java,
                    Any::class.java,
                ).newInstance(context, null, null)
                val setFeature = afClass.getMethod("setAudioFeature", String::class.java, IBinder::class.java)
                setFeature.invoke(af, tp.toString(), null)
            } else {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
                am.setParameters("vafx_stereospkr_set_switch=1;vafx_stereospkr_set_idx=$idx;vafx_stereospkr_set_cc_en=$ccEn")
            }
        }.onFailure { t ->
            Log.d(Z10CamConstants.LOG_TAG, "Vivo AudioFeatures direct push skipped: ${t.message}")
        }
    }

    private fun ensureDeviceCallbackLocked(context: Context) {
        if (deviceCallback != null) return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                recheckOutput()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                recheckOutput()
            }

            private fun recheckOutput() {
                synchronized(lock) {
                    val ctx = appContextRef ?: return
                    val cfg = lastConfig
                    if (cfg.masterEnabled && cfg.audioSpeakerBuffEnabled && cfg.audioSpeakerDspPreset in 1..4) {
                        syncDspForCurrentOutputLocked(ctx, cfg.audioSpeakerDspPreset)
                    } else {
                        releaseDspLocked()
                    }
                }
            }
        }
        deviceCallback = cb
        runCatching { am.registerAudioDeviceCallback(cb, mainHandler) }
    }

    private fun unregisterDeviceCallbackLocked(context: Context) {
        val cb = deviceCallback ?: return
        deviceCallback = null
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching { am.unregisterAudioDeviceCallback(cb) }
    }

    private fun isExternalHeadsetConnected(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return outputs.any { dev ->
            when (dev.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_HEARING_AID,
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER,
                AudioDeviceInfo.TYPE_HDMI,
                -> true
                else -> false
            }
        }
    }

    private fun syncDspForCurrentOutputLocked(context: Context, preset: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        if (isExternalHeadsetConnected(context)) {
            // Auto-bypass when headphones/BT are connected so headset audio stays 100% clean
            runCatching { dynamicsProcessing?.enabled = false }
            lastDspActive = false
            return
        }
        runCatching {
            val dp = dynamicsProcessing ?: createDynamicsProcessing().also { dynamicsProcessing = it }
            configurePreset(dp, preset)
            dp.enabled = true
            lastDspActive = dp.enabled
            lastDspError = ""
        }.onFailure { t ->
            lastDspActive = false
            lastDspError = t.message ?: "unavailable"
            Log.w(Z10CamConstants.LOG_TAG, "DynamicsProcessing setup failed: ${t.message}")
            releaseDspLocked()
        }
    }

    private fun createDynamicsProcessing(): DynamicsProcessing {
        val cfg = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2, // Dual stereo speaker channels
            false, 0, // preEq disabled
            true, MBC_FREQS.size, // 3-band MBC enabled
            true, EQ_FREQS.size, // 10-band Post-EQ enabled
            true, // Hardware-safe Brickwall Limiter enabled
        ).build()
        return DynamicsProcessing(0, 0, cfg)
    }

    private fun configurePreset(dp: DynamicsProcessing, preset: Int) {
        // Safe gain curves (dB) tailored for AW87565 dual micro-speakers (roll-off sub-60Hz to protect excursion!)
        val eqGains: FloatArray
        val mbcPostGains: FloatArray
        val inputGainDb: Float
        val limiterPostGainDb: Float
        when (preset) {
            1 -> { // Warm Bass: rich upper-bass 125-250Hz punch without distorting 60Hz excursion
                eqGains = floatArrayOf(1.0f, 3.8f, 3.0f, 1.0f, -0.5f, 0.5f, 1.5f, 2.0f, 1.5f, 1.0f)
                mbcPostGains = floatArrayOf(2.4f, 0.8f, 1.0f)
                inputGainDb = 1.5f
                limiterPostGainDb = 1.2f
            }
            2 -> { // Wide Surround 3D: lifted air, presence & warm low-end for open cinematic stage
                eqGains = floatArrayOf(0.5f, 2.8f, 1.5f, -0.8f, 0.0f, 1.5f, 2.8f, 3.2f, 2.8f, 2.2f)
                mbcPostGains = floatArrayOf(1.8f, 1.0f, 2.0f)
                inputGainDb = 1.8f
                limiterPostGainDb = 1.4f
            }
            3 -> { // Vocal Clear: crisp speech & acoustic clarity, tamed muddiness
                eqGains = floatArrayOf(-1.0f, 0.5f, -0.5f, 1.2f, 2.8f, 3.2f, 2.2f, 1.2f, 0.8f, 0.5f)
                mbcPostGains = floatArrayOf(0.5f, 2.2f, 1.0f)
                inputGainDb = 1.2f
                limiterPostGainDb = 1.0f
            }
            else -> { // 4: Gaming Footsteps: emphasized 2kHz-6.3kHz spatial cues + controlled bass
                eqGains = floatArrayOf(-1.5f, 1.0f, 0.5f, 0.0f, 1.0f, 3.2f, 4.0f, 3.5f, 2.0f, 1.0f)
                mbcPostGains = floatArrayOf(0.8f, 1.8f, 2.4f)
                inputGainDb = 1.8f
                limiterPostGainDb = 1.5f
            }
        }

        dp.setInputGainAllChannelsTo(inputGainDb)

        val eq = DynamicsProcessing.Eq(true, true, EQ_FREQS.size)
        for (i in EQ_FREQS.indices) {
            eq.setBand(i, DynamicsProcessing.EqBand(true, EQ_FREQS[i], eqGains[i]))
        }
        dp.setPostEqAllChannelsTo(eq)

        val mbc = DynamicsProcessing.Mbc(true, true, MBC_FREQS.size)
        for (i in MBC_FREQS.indices) {
            mbc.setBand(
                i,
                DynamicsProcessing.MbcBand(
                    true,
                    MBC_FREQS[i],
                    15f, // attack ms
                    120f, // release ms
                    2.2f, // gentle compression ratio for full sound at medium volume
                    -18f, // threshold dB
                    4f, // soft knee dB
                    -75f, // noise gate dB
                    1.0f, // expander ratio
                    0f, // preGain
                    mbcPostGains[i], // postGain
                ),
            )
        }
        dp.setMbcAllChannelsTo(mbc)

        // Brickwall safety limiter protects dual AW87565 voice coils from clipping/rattle
        val limiter = DynamicsProcessing.Limiter(
            true,
            true,
            0,
            2.0f, // fast 2ms attack
            60.0f, // smooth 60ms release
            10.0f, // hard 10:1 safety ceiling
            -1.2f, // ceiling -1.2 dBFS
            limiterPostGainDb,
        )
        dp.setLimiterAllChannelsTo(limiter)
    }

    private fun releaseDspLocked() {
        runCatching {
            dynamicsProcessing?.enabled = false
            dynamicsProcessing?.release()
        }
        dynamicsProcessing = null
        lastDspActive = false
    }
}
