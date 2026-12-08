package com.muvi.player

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muvi.core.model.FeatureFlags
import com.muvi.designsystem.theme.MuviTheme
import com.muvi.player.ui.MuviRoot
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as MuviApp).container
        val sharedUrl = extractSharedUrl(intent)
        setContent {
            val reduced by container.preferences.reducedEffectsFlow.collectAsStateWithLifecycle(initialValue = false)
            val resumePlayback by container.preferences.resumePlaybackFlow.collectAsStateWithLifecycle(initialValue = true)
            val wifiOnlyDownloads by container.preferences.wifiOnlyDownloadsFlow.collectAsStateWithLifecycle(initialValue = false)
            val featureFlags by container.preferences.featureFlagsFlow.collectAsStateWithLifecycle(initialValue = FeatureFlags())
            var shared by rememberSaveable { mutableStateOf(sharedUrl) }
            val scope = rememberCoroutineScope()
            MuviTheme(reducedEffects = reduced) {
                MuviRoot(
                    repository = container.mediaRepository,
                    music = container.music,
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    private fun extractSharedUrl(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND) return null
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim() ?: return null
        return text.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    }
}
