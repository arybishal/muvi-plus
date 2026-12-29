package com.muvi.player

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muvi.designsystem.theme.MuviTheme
import com.muvi.designsystem.theme.MuviThemeMode
import com.muvi.feature.settings.UpdateAvailableDialog
import com.muvi.feature.settings.UpdateChecker
import com.muvi.player.ui.MuviRoot
import com.muvi.player.ui.OnboardingScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var frameTiming: FrameTimingMonitor? = null

    // Shared links / opened videos can arrive while the app is already running
    // (onNewIntent), so they live in observable state, not just onCreate locals.
    private val sharedUrlState = mutableStateOf<String?>(null)
    private val openVideoState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestMaxRefreshRate()
        if (BuildConfig.DEBUG) {
            val rate = currentDisplay()?.refreshRate ?: 60f
            frameTiming = FrameTimingMonitor(window, rate).also { it.start() }
        }
        runCatching { handleIntent(intent) }
        val container = (application as MuviApp).container
        setContent {
            val themeModeName by container.preferences.themeModeFlow
                .collectAsStateWithLifecycle(initialValue = "system")
            val dynamicColor by container.preferences.dynamicColorFlow
                .collectAsStateWithLifecycle(initialValue = false)
            val reduced by container.preferences.reducedEffectsFlow
                .collectAsStateWithLifecycle(initialValue = false)
            val onboardingDone by container.preferences.onboardingDoneFlow
                .collectAsStateWithLifecycle(initialValue = true)
            val mode = when (themeModeName.lowercase()) {
                "light" -> MuviThemeMode.LIGHT
                "amoled" -> MuviThemeMode.AMOLED
                "dark" -> MuviThemeMode.DARK
                else -> MuviThemeMode.SYSTEM
            }
            val dark = when (mode) {
                MuviThemeMode.LIGHT -> false
                MuviThemeMode.SYSTEM -> isSystemInDarkTheme()
                else -> true
            }
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                )
            }
            val scope = rememberCoroutineScope()
            var updateInfo by remember { mutableStateOf<UpdateChecker.UpdateInfo?>(null) }
            LaunchedEffect(Unit) {
                // Silent, throttled update check like DigiRoom/BFPT: popup only
                // when a newer GitHub release exists.
                updateInfo = runCatching {
                    UpdateChecker.checkForUpdateThrottled(
                        context = this@MainActivity,
                        repo = "arybishal/muvi-plus",
                        currentVersion = BuildConfig.VERSION_NAME
                    )
                }.getOrNull()
            }
            MuviTheme(mode = mode, dynamicColor = dynamicColor, reducedEffects = reduced) {
                if (!onboardingDone) {
                    OnboardingScreen(
                        onDone = {
                            scope.launch { container.preferences.setOnboardingDone(true) }
                        }
                    )
                } else {
                    MuviRoot(
                        repository = container.mediaRepository,
                        downloads = container.downloads,
                        preferences = container.preferences,
                        sharedUrl = sharedUrlState.value,
                        onConsumeSharedUrl = { sharedUrlState.value = null },
                        openVideoUri = openVideoState.value,
                        onConsumeOpenVideoUri = { openVideoState.value = null }
                    )
                }
                updateInfo?.let { info ->
                    UpdateAvailableDialog(
                        info = info,
                        onDismiss = { updateInfo = null }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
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
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                extractFirstUrl(text)?.let { sharedUrlState.value = it }
            }
            Intent.ACTION_VIEW -> {
                intent.data?.toString()?.let { openVideoState.value = it }
            }
        }
    }

    private fun requestMaxRefreshRate() {
        runCatching { requestMaxRefreshRateInner() }
    }

    private fun requestMaxRefreshRateInner() {
        val display = currentDisplay() ?: return
        val maxRate = display.supportedModes?.maxOfOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredRefreshRate = maxRate }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val mode = display.supportedModes.maxByOrNull { it.refreshRate }
            if (mode != null) {
                window.attributes = window.attributes.apply { preferredDisplayModeId = mode.modeId }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun currentDisplay(): android.view.Display? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else windowManager.defaultDisplay

    companion object {
        fun extractFirstUrl(text: String): String? = com.muvi.player.extractFirstUrl(text)
    }
}
