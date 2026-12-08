package com.z10cam.app

import android.content.res.Configuration
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.view.WindowCompat
import com.z10cam.core.model.UiEngine
import com.z10cam.core.prefs.ConfigRepository
import com.z10cam.core.util.LocaleManager
import com.z10cam.core.util.UserActivityMonitor
import com.z10cam.ui.coui.CouiRootApp
import com.z10cam.ui.miuix.MiuixRootApp

class MainActivity : AppCompatActivity() {

    private lateinit var repository: ConfigRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        UserActivityMonitor.notifyUserInteraction()

        repository = ConfigRepository.getInstance(this)
        if (repository.appPrefs.value.sharedStudio.keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        repository.initXposedService()
        repository.refreshEnvironment()

        setContent {
            val appPrefs by repository.appPrefs.collectAsState()
            val config = LocalConfiguration.current
            val systemDark = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val activeColorMode = when (appPrefs.uiEngine) {
                UiEngine.COUI -> appPrefs.coui.colorMode
                UiEngine.MIUIX -> appPrefs.miuix.colorMode
            }
            val isDark = when (activeColorMode) {
                1, 4 -> false
                2, 5, 6 -> true
                else -> systemDark
            }
            val keepAwake = appPrefs.sharedStudio.keepScreenOn
            SideEffect {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
                if (keepAwake) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
            Crossfade(targetState = appPrefs.uiEngine, label = "z10camUiEngineSwitch") { engine ->
                when (engine) {
                    UiEngine.COUI -> CouiRootApp(
                        repository = repository,
                        onLanguageSelected = { lang -> LocaleManager.applyLanguage(lang) },
                    )
                    UiEngine.MIUIX -> MiuixRootApp(
                        repository = repository,
                        onLanguageSelected = { lang -> LocaleManager.applyLanguage(lang) },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        UserActivityMonitor.notifyUserInteraction()
        UserActivityMonitor.setWindowFocused(true)
        if (::repository.isInitialized) {
            if (repository.appPrefs.value.sharedStudio.keepScreenOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            repository.refreshEnvironment()
        }
    }

    override fun onPause() {
        UserActivityMonitor.setWindowFocused(false)
        super.onPause()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        UserActivityMonitor.notifyUserInteraction()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        UserActivityMonitor.setWindowFocused(hasFocus)
        if (hasFocus) {
            UserActivityMonitor.notifyUserInteraction()
        }
    }
}
