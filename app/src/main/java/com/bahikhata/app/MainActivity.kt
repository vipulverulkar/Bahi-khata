package com.bahikhata.app

import android.app.Activity
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import com.bahikhata.app.core.designsystem.BahiKhataTheme
import com.bahikhata.app.core.navigation.BahiKhataNavGraph
import com.bahikhata.app.feature.settings.SettingsViewModel
import androidx.activity.viewModels
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    private val settingsViewModel: SettingsViewModel by viewModels()
    private val lockViewModel: com.bahikhata.app.feature.auth.AppLockViewModel by viewModels()

    private var openReminders: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        openReminders = intent?.getBooleanExtra(
            com.bahikhata.app.feature.reminders.DueReminderWorker.EXTRA_OPEN_REMINDERS, false
        ) == true
        // Required before super.onCreate so windows draw edge-to-edge on
        // targetSdk 35+ (status/navigation bars become transparent).
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val theme by settingsViewModel.theme.collectAsState()
            val secure by settingsViewModel.secureScreen.collectAsState()
            // Keep balances out of the recent-apps preview and screenshots
            // unless the owner turned this off.
            DisposableEffect(secure) {
                if (secure) {
                    window.setFlags(
                        android.view.WindowManager.LayoutParams.FLAG_SECURE,
                        android.view.WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                }
                onDispose { }
            }
            val darkTheme = theme.isDark(this)
            // Keep status/navigation icons contrasting with the theme,
            // including when the user switches themes at runtime.
            val view = LocalView.current
            val context = LocalContext.current
            DisposableEffect(darkTheme) {
                val window = (context as? Activity)?.window
                if (window != null) {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !darkTheme
                    controller.isAppearanceLightNavigationBars = !darkTheme
                }
                onDispose { }
            }
            BahiKhataTheme(darkTheme = darkTheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    BahiKhataNavGraph(openReminders = openReminders)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lockViewModel.onForegrounded()
    }

    override fun onStop() {
        super.onStop()
        // Rotation also stops the activity; it is not "leaving the app".
        if (!isChangingConfigurations) lockViewModel.onBackgrounded()
    }
}
