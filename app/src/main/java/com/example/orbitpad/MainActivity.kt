package com.example.orbitpad

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.orbitpad.ui.AppViewModel
import com.example.orbitpad.ui.OrbitPadRoot
import com.example.orbitpad.ui.OrbitViewModelFactory
import com.example.orbitpad.ui.overview.OverviewViewModel
import com.example.orbitpad.ui.theme.OrbitPadTheme
import kotlinx.coroutines.launch

/** FragmentActivity (not ComponentActivity) because androidx.biometric's BiometricPrompt requires it. */
class MainActivity : FragmentActivity() {

    private val appViewModel: AppViewModel by viewModels { OrbitViewModelFactory }
    private val overviewViewModel: OverviewViewModel by viewModels { OrbitViewModelFactory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by appViewModel.uiState.collectAsStateWithLifecycle()
            // Draw nothing for the few ms before settings load, rather than a dark-theme frame
            // that then flips to Daylight.
            if (!state.loaded) return@setContent
            val dark = state.darkTheme

            // System bar icons follow the in-app theme, not the system setting.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
                onDispose {}
            }

            OrbitPadTheme(darkTheme = dark, astronautTheme = state.isAstronautThemeActive) {
                OrbitPadRoot(appViewModel, overviewViewModel)
            }
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: android.content.Intent?) {
        val uri = intent?.data ?: return
        if (intent.action == android.content.Intent.ACTION_VIEW) {
            val path = uri.path ?: ""
            if (path.endsWith(".orbitnote") || uri.toString().contains(".orbitnote") || intent.type?.contains("orbitpad") == true) {
                lifecycleScope.launch {
                    val container = (application as OrbitPadApp).container
                    val newNoteId = container.capsule.importSingleNote(uri)
                    if (newNoteId != null) {
                        appViewModel.showMessage("Note imported successfully")
                    } else {
                        appViewModel.showMessage("Couldn't import note")
                    }
                }
            }
        }
    }
}
