package com.muvi.player

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastwave.app.ui.theme.LastWaveTheme
import com.lastwave.app.ui.theme.ThemeViewModel
import com.muvi.core.model.FeatureFlags
import com.muvi.designsystem.theme.MuviTheme
import com.muvi.player.ui.MuviRoot
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private var frameTiming: FrameTimingMonitor? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE)
        )
        requestMaxRefreshRate()
        if (BuildConfig.DEBUG) {
            val rate = currentDisplay()?.refreshRate ?: 60f
            frameTiming = FrameTimingMonitor(window, rate).also { it.start() }
        }
        val container = (application as MuviApp).container
        val sharedUrl = extractSharedUrl(intent)
        setContent {
            // One theme for the whole app: the Music section supplies it.
            val themeViewModel: ThemeViewModel = hiltViewModel()
            val themeState by themeViewModel.uiState.collectAsStateWithLifecycle()
            val reduced by container.preferences.reducedEffectsFlow.collectAsStateWithLifecycle(initialValue = false)
            val resumePlayback by container.preferences.resumePlaybackFlow.collectAsStateWithLifecycle(initialValue = true)
            val wifiOnlyDownloads by container.preferences.wifiOnlyDownloadsFlow.collectAsStateWithLifecycle(initialValue = false)
            val featureFlags by container.preferences.featureFlagsFlow.collectAsStateWithLifecycle(initialValue = FeatureFlags())
            var shared by rememberSaveable { mutableStateOf(sharedUrl) }
            val scope = rememberCoroutineScope()
            LastWaveTheme(themeState = themeState) {
            MuviTheme(reducedEffects = reduced) {
                MuviRoot(
                    repository = container.mediaRepository,
                    downloads = container.downloads,
                    reducedEffects = reduced,
                    onSetReducedEffects = { enabled -> scope.launch { container.preferences.setReducedEffects(enabled) } },
                    resumePlayback = resumePlayback,
                    onSetResumePlayback = { enabled -> scope.launch { container.preferences.setResumePlayback(enabled) } },
                    wifiOnlyDownloads = wifiOnlyDownloads,
                    onSetWifiOnlyDownloads = { enabled -> scope.launch { container.preferences.setWifiOnlyDownloads(enabled) } },
                    featureFlags = featureFlags,
                    onSetFeatureFlags = { flags -> scope.launch { container.preferences.setFeatureFlags(flags) } },
                    sharedUrl = shared,
                    onConsumeSharedUrl = { shared = null }
                )
            }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Some devices reset the window rate after a pause; ask for the top mode again.
        requestMaxRefreshRate()
    }

    override fun onDestroy() {
        frameTiming?.stop()
        frameTiming = null
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    /**
     * Asks the display for its highest mode. Compose paints on every display frame, so a
     * 120 Hz panel then gets 120 frames per second instead of the default 60 Hz mode.
     */
    private fun requestMaxRefreshRate() {
        val display = currentDisplay() ?: return
        val maxRate = display.supportedModes?.maxOfOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredRefreshRate = maxRate }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            // Also pick the display mode closest to that rate for this window.
            val mode = display.supportedModes.maxByOrNull { it.refreshRate }
            if (mode != null) {
                window.attributes = window.attributes.apply { preferredDisplayModeId = mode.modeId }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun currentDisplay(): android.view.Display? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else windowManager.defaultDisplay

    private fun extractSharedUrl(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND) return null
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim() ?: return null
        return text.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    }
}
