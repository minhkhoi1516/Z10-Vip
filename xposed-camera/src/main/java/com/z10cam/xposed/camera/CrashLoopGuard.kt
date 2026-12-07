package com.z10cam.xposed.camera

import android.os.SystemClock
import android.util.Log
import com.z10cam.core.model.Z10CamConstants
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class CrashGuardState(
    val consecutiveFastCrashes: Int = 0,
    val lastCrashTimestampMs: Long = 0L,
    val lastResetNonce: Int = 0,
    val lastCrashReason: String = "",
)

/**
 * Tracks rapid uncaught crashes inside com.android.camera's private filesDir.
 * If 2 crashes happen shortly after startup (within 12s of launch), Safe Mode engages
 * on the next launch and bypasses Tier 2 Experimental & Tier 3 Raw Feature overrides
 * while keeping Tier 1 Safe hooks and telemetry active.
 */
class CrashLoopGuard(private val dataDir: String) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val guardFile: File
        get() = File(File(dataDir, "files"), "z10cam_guard.json")

    private val launchElapsedMs: Long = SystemClock.elapsedRealtime()

    @Volatile
    var state: CrashGuardState = CrashGuardState()
        private set

    @Volatile
    var safeModeActive: Boolean = false
        private set

    fun evaluateOnProcessStart(autoSafeModeEnabled: Boolean, resetNonce: Int): Boolean {
        val loaded = readState()
        val effective = if (resetNonce != loaded.lastResetNonce) {
            CrashGuardState(
                consecutiveFastCrashes = 0,
                lastCrashTimestampMs = 0L,
                lastResetNonce = resetNonce,
                lastCrashReason = "",
            ).also { writeState(it) }
        } else {
            loaded
        }
        state = effective
        safeModeActive = autoSafeModeEnabled && effective.consecutiveFastCrashes >= CRASH_THRESHOLD
        return safeModeActive
    }

    fun markProcessStable() {
        if (state.consecutiveFastCrashes == 0 && state.lastCrashReason.isEmpty()) return
        val cleared = state.copy(consecutiveFastCrashes = 0, lastCrashReason = "")
        state = cleared
        writeState(cleared)
    }

    fun installUncaughtExceptionHandler(onRecorded: ((String) -> Unit)? = null) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val uptimeMs = SystemClock.elapsedRealtime() - launchElapsedMs
                val reason = "${throwable.javaClass.simpleName}: ${throwable.message.orEmpty().take(160)}"
                val nextCount = if (uptimeMs <= FAST_CRASH_WINDOW_MS) {
                    state.consecutiveFastCrashes + 1
                } else {
                    1
                }
                val updated = state.copy(
                    consecutiveFastCrashes = nextCount,
                    lastCrashTimestampMs = System.currentTimeMillis(),
                    lastCrashReason = reason,
                )
                state = updated
                writeState(updated)
                onRecorded?.invoke("Uncaught crash (${uptimeMs}ms, #$nextCount): $reason")
            }.onFailure {
                Log.w(Z10CamConstants.LOG_TAG, "CrashLoopGuard write failed: ${it.message}")
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun readState(): CrashGuardState {
        return runCatching {
            val file = guardFile
            if (!file.exists()) return CrashGuardState()
            json.decodeFromString<CrashGuardState>(file.readText())
        }.getOrDefault(CrashGuardState())
    }

    private fun writeState(value: CrashGuardState) {
        runCatching {
            val file = guardFile
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(value))
        }
    }

    companion object {
        const val CRASH_THRESHOLD = 2
        const val FAST_CRASH_WINDOW_MS = 12_000L
        const val STABLE_UPTIME_MS = 8_000L
    }
}
