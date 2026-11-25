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

    override fun onCreate(savedInstanceState: Bundle?) {
        // Required before super.onCreate so windows draw edge-to-edge on
        // targetSdk 35+ (status/navigation bars become transparent).
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val theme by settingsViewModel.theme.collectAsState()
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
                    BahiKhataNavGraph()
                }
            }
        }
    }
}
