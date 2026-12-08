package com.z10cam.core.util

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tracks user touch interaction in MainActivity so looping video wallpapers (especially with audio)
 * automatically pause shortly before the system's SCREEN_OFF_TIMEOUT expires, allowing OriginOS 6
 * to dim and turn off the screen normally without being blocked by active MediaPlayer/AudioMix playback.
 */
object UserActivityMonitor {
    private val _lastInteractionElapsedMs = MutableStateFlow(SystemClock.elapsedRealtime())
    val lastInteractionElapsedMs: StateFlow<Long> = _lastInteractionElapsedMs.asStateFlow()

    private val _isWindowFocused = MutableStateFlow(true)
    val isWindowFocused: StateFlow<Boolean> = _isWindowFocused.asStateFlow()

    fun notifyUserInteraction() {
        _lastInteractionElapsedMs.value = SystemClock.elapsedRealtime()
    }

    fun setWindowFocused(focused: Boolean) {
        if (_isWindowFocused.value != focused) {
            _isWindowFocused.value = focused
        }
    }

    /**
     * Computes when background video/audio should pause before system screen-off timeout.
     * Leaves a clean 6-12s quiet window so Android PowerManager & OriginOS dim/sleep on schedule.
     */
    fun computeIdlePauseDelayMs(context: Context): Long {
        val timeoutMs = runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_OFF_TIMEOUT,
                60_000,
            ).toLong()
        }.getOrDefault(60_000L).coerceIn(15_000L, 600_000L)
        return (timeoutMs - 2_500L).coerceAtLeast(10_000L)
    }
}
