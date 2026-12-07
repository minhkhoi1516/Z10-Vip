package com.z10cam.core.util

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class RootCmdResult(
    val ok: Boolean,
    val stdout: String,
    val stderr: String = "",
)

/**
 * Clean coroutine-based Root (`su`) toolkit for Z10 Vip:
 * - RMS Fixed Refresh Rate (clean binder/display-rate control without corrupting GameCube MEMC settings!)
 * - Disable FLA (/sys/rsc/fas/fla_enable) on OriginOS 6
 * - TempRoot-safe Quick Actions: Soft Reboot (zygote restart keeping TempRoot!), Restart SystemUI,
 *   Restart MusicWidgetMix, Restart GameCube/GameWatch, Restart Launcher.
 */
object RootToolkit {

    private const val FLA_NODE = "/sys/rsc/fas/fla_enable"

    suspend fun runSu(command: String, timeoutSec: Long = 10L): RootCmdResult = withContext(Dispatchers.IO) {
        runCatching {
            val proc = ProcessBuilder("su", "-c", command).start()
            val out = BufferedReader(InputStreamReader(proc.inputStream)).use { it.readText().trim() }
            val err = BufferedReader(InputStreamReader(proc.errorStream)).use { it.readText().trim() }
            val finished = proc.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                RootCmdResult(false, out, "timeout")
            } else {
                RootCmdResult(proc.exitValue() == 0, out, err)
            }
        }.getOrElse { tr ->
            RootCmdResult(false, "", tr.message ?: "su failed")
        }
    }

    suspend fun hasRoot(): Boolean = runSu("id -u").let { it.ok && it.stdout.trim() == "0" }

    /**
     * Reads current OriginOS 6 FLA state (`/sys/rsc/fas/fla_enable`).
     * Returns null if node does not exist or root unavailable.
     */
    suspend fun readFlaState(): Int? {
        val r = runSu("if [ -e $FLA_NODE ]; then cat $FLA_NODE; else echo MISSING; fi")
        if (!r.ok || r.stdout == "MISSING") return null
        return r.stdout.trim().toIntOrNull()
    }

    /**
     * Disables (`0`) or restores (`1`) Frame-Load-Aware (FLA) CPU capping on OriginOS 6.
     */
    suspend fun setFlaDisabled(disable: Boolean): RootCmdResult {
        val target = if (disable) "0" else "1"
        return runSu("if [ -e $FLA_NODE ]; then echo $target > $FLA_NODE && cat $FLA_NODE; else exit 2; fi")
    }

    /**
     * Clean RMS / Display refresh-rate control via Root without writing destructive GameCube MEMC keys
     * (`gamecube_frame_interpolation` / `nova_memc_status`) into Settings.System.
     * Supports 60 / 90 / 120 / 144 Hz and clean auto-release (0).
     */
    suspend fun applyRootRefreshRate(hz: Int, tier: Int = 8, restoreMode: Int = 0): RootCmdResult {
        return if (hz <= 0) {
            val targetGlobal = if (restoreMode > 0) 120 else 0
            runSu(
                "settings delete system min_refresh_rate; " +
                    "settings delete system peak_refresh_rate; " +
                    "settings put system vivo_screen_refresh_rate_mode $targetGlobal; " +
                    "settings put global vivo_screen_refresh_rate_mode $targetGlobal; " +
                    "service call SurfaceFlinger 1035 i32 -1 >/dev/null 2>&1 || true",
            )
        } else {
            val rate = hz.coerceIn(60, 144).toFloat()
            val modeVal = when {
                hz >= 144 -> 144
                hz >= 120 -> 120
                hz >= 90 -> 90
                else -> 60
            }
            // Tier 9 (105100) pins min=peak=target; Tier 8 (104999 DC-Safe) keeps Vivo DC dimming intact
            val minVal = if (tier >= 9) rate else (if (hz >= 120) rate else 60f)
            runSu(
                "settings put system peak_refresh_rate $rate; " +
                    "settings put system min_refresh_rate $minVal; " +
                    "settings put system vivo_screen_refresh_rate_mode $modeVal; " +
                    "settings put global vivo_screen_refresh_rate_mode $modeVal",
            )
        }
    }

    /**
     * Detached KernelSU / SukiSU / APatch Manager-grade userspace Soft Reboot script.
     * Runs inside `setsid` so `stop` never terminates the subshell before `start` completes.
     * Preserves the Linux kernel and TempRoot while cleanly restarting Android userspace + LSPosed/KSU late-load.
     */
    const val KSU_SOFT_REBOOT_SHELL: String =
        "[ \"\$(id -u)\" = \"0\" ] || exit 1; " +
            "setsid /system/bin/sh -c '" +
            "if [ -x /data/adb/ksu/bin/ksud ] && /data/adb/ksu/bin/ksud soft-reboot; then exit 0; fi; " +
            "if [ -x /data/adb/ksud ] && /data/adb/ksud soft-reboot; then exit 0; fi; " +
            "if [ -x /data/adb/ap/bin/apd ] && /data/adb/ap/bin/apd soft-reboot; then exit 0; fi; " +
            "if command -v ksud >/dev/null 2>&1 && ksud soft-reboot; then exit 0; fi; " +
            "if command -v apd >/dev/null 2>&1 && apd soft-reboot; then exit 0; fi; " +
            "setprop sys.boot_completed 0; stop; sleep 2; start" +
            "' </dev/null >/dev/null 2>&1 &"

    /**
     * Genuine KernelSU / SukiSU / APatch Soft Reboot (restarts userspace via `ksud soft-reboot` /
     * `apd soft-reboot` / `stop; sleep 2; start` without rebooting kernel -> keeps TempRoot!).
     */
    suspend fun softReboot(): RootCmdResult = runSu(KSU_SOFT_REBOOT_SHELL, timeoutSec = 15L)

    /**
     * Synchronous version of [softReboot] for trusted system-bridge callers running on a worker thread.
     */
    fun softRebootBlocking(timeoutSec: Long = 15L): Boolean = runCatching {
        val proc = ProcessBuilder("su", "-c", KSU_SOFT_REBOOT_SHELL).start()
        val finished = proc.waitFor(timeoutSec, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            false
        } else {
            proc.exitValue() == 0
        }
    }.getOrDefault(false)

    private suspend fun runSuBestEffort(body: String, timeoutSec: Long = 10L): RootCmdResult =
        runSu("[ \"\$(id -u)\" = \"0\" ] || exit 126; $body; exit 0", timeoutSec)

    private fun killPidsCmd(vararg names: String): String {
        val joined = names.joinToString(" ")
        return "for p in \$(pidof $joined 2>/dev/null); do kill -9 \"\$p\" 2>/dev/null; done"
    }

    suspend fun restartSystemUi(): RootCmdResult =
        runSuBestEffort(killPidsCmd("com.android.systemui"))

    suspend fun restartOriginIsland(): RootCmdResult =
        runSuBestEffort(
            "am force-stop com.vivo.musicwidgetmix 2>/dev/null; " +
                "am force-stop com.vivo.systemuiplugin 2>/dev/null; " +
                killPidsCmd("com.android.systemui", "com.vivo.systemuiplugin:island"),
        )

    suspend fun restartOriginLockscreen(): RootCmdResult =
        runSuBestEffort(
            "am force-stop com.vivo.musicwidgetmix 2>/dev/null; " +
                killPidsCmd("com.android.systemui"),
        )

    suspend fun restartOriginSystem(): RootCmdResult =
        runSuBestEffort(
            "am force-stop com.bbk.launcher2 2>/dev/null; " +
                "am force-stop com.android.settings 2>/dev/null; " +
                "am force-stop com.vivo.upslide 2>/dev/null",
        )

    suspend fun restartCameraAndGallery(): RootCmdResult =
        runSuBestEffort(
            "am force-stop com.android.camera 2>/dev/null; " +
                "am force-stop com.vivo.gallery 2>/dev/null",
        )

    suspend fun restartMusicWidget(): RootCmdResult =
        runSuBestEffort("am force-stop com.vivo.musicwidgetmix 2>/dev/null")

    /**
     * Restarts GameCube / GameWatch (and optionally PEM) using `pidof` + `kill -9` instead of `am force-stop`.
     * `am force-stop` marks packages `FLAG_STOPPED`, preventing Vivo's game-launch triggers from
     * spawning the GameCube sidebar until a soft reboot!
     */
    suspend fun restartGameCube(includePem: Boolean = false): RootCmdResult =
        if (includePem) {
            runSuBestEffort(
                killPidsCmd("com.vivo.gamecube", "com.vivo.gamewatch", "com.vivo.pem", "com.pemPieProcess"),
            )
        } else {
            runSuBestEffort(
                killPidsCmd("com.vivo.gamecube", "com.vivo.gamewatch"),
            )
        }

    suspend fun restartPem(): RootCmdResult =
        runSuBestEffort(killPidsCmd("com.vivo.pem", "com.pemPieProcess"))

    suspend fun restartLauncher(): RootCmdResult =
        runSuBestEffort("am force-stop com.bbk.launcher2 2>/dev/null")

    suspend fun restartSettings(): RootCmdResult =
        runSuBestEffort("am force-stop com.android.settings 2>/dev/null")

    suspend fun restartMediaAndRecorder(): RootCmdResult =
        runSuBestEffort(
            "am force-stop com.vivo.videoeditor 2>/dev/null; " +
                "am force-stop com.vivo.audiofx 2>/dev/null; " +
                "am force-stop com.android.bbksoundrecorder 2>/dev/null",
        )

    suspend fun restartAudioAndRecorder(): RootCmdResult =
        runSuBestEffort(
            "am force-stop com.vivo.audiofx 2>/dev/null; " +
                "am force-stop com.android.bbksoundrecorder 2>/dev/null",
        )

    suspend fun restartVideoEditor(): RootCmdResult =
        runSuBestEffort("am force-stop com.vivo.videoeditor 2>/dev/null")

    /**
     * Persists native Vivo Stereo Speaker profile (`stereo_outside = 1;<idx>`) via root
     * and nudges `com.vivo.audiofx` so changes take effect cleanly without reboot.
     */
    suspend fun applySpeakerStereoDsp(enabled: Boolean, profileIdx: Int): RootCmdResult {
        val targetIdx = if (enabled) profileIdx else 0
        return runSu("settings put system stereo_outside \"1;$targetIdx\"")
    }

    /**
     * Opens Vivo's native Super Audio Stereo Speaker panel (`com.vivo.audiofx/.soundquality.activity.StereoEffectActivity`).
     */
    fun openVivoSpeakerSettings(context: Context): Boolean {
        val intents = listOf(
            android.content.Intent("bbk.media.action.stereo.DISPLAY_AUDIOFX_STRREO_EFFECT"),
            android.content.Intent("bbk.media.action.stereo.DISPLAY_AUDIOFX_CONTROL_PANEL"),
            android.content.Intent("bbk.media.action.DISPLAY_AUDIO_EQUALIZER_PANEL"),
            android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS),
        )
        for (intent in intents) {
            val launched = runCatching {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return true
        }
        return false
    }

    suspend fun applyGlobalTouchMax(enable: Boolean): RootCmdResult {
        return if (enable) {
            runSu("settings put system vts_game_para_adjust 1,7,7,7")
        } else {
            runSu("settings put system vts_game_para_adjust 0,3,3,3")
        }
    }

    fun readSystemProperty(key: String, defaultValue: String = ""): String = runCatching {
        val cls = Class.forName("android.os.SystemProperties")
        val m = cls.getMethod("get", String::class.java, String::class.java)
        (m.invoke(null, key, defaultValue) as? String) ?: defaultValue
    }.getOrDefault(defaultValue)

    fun isPackageInstalled(context: Context, pkg: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    }.getOrDefault(false)
}
