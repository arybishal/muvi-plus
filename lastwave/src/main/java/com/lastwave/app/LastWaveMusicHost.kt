package com.lastwave.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.lastwave.app.ui.common.ArtworkViewModel
import com.lastwave.app.ui.common.LocalArtworkCellular
import com.lastwave.app.ui.common.LocalMusicExitAction
import com.lastwave.app.ui.common.LocalArtworkViewModel
import com.lastwave.app.ui.navigation.LastWaveNavHost
import com.lastwave.app.ui.navigation.Screen
import com.lastwave.app.ui.player.PlayerHost
import com.lastwave.app.ui.theme.LastWaveTheme
import com.lastwave.app.ui.theme.ThemeViewModel

/**
 * The complete LastWave music player, rendered inside MUVI's Music tab.
 *
 * This mirrors LastWave's own MainShellActivity content one to one: same theme,
 * same shell, same dock, same mini player, same player and same screens. Only
 * the launch splash and the activity-hosted pieces (intents, splash screen)
 * are left to MUVI's own activity.
 */
@Composable
fun LastWaveMusicHost(onExit: () -> Unit = {}) {
    val themeViewModel: ThemeViewModel = hiltViewModel()
    val themeState by themeViewModel.uiState.collectAsStateWithLifecycle()

    LastWaveTheme(themeState = themeState) {
        val currentConfig = LocalViewConfiguration.current
        val customViewConfig = androidx.compose.runtime.remember(currentConfig) {
            object : androidx.compose.ui.platform.ViewConfiguration by currentConfig {
                override val touchSlop: Float
                    get() = currentConfig.touchSlop * 1.5f
                override val minimumTouchTargetSize: DpSize
                    get() = DpSize(48.dp, 48.dp)
            }
        }
        CompositionLocalProvider(LocalViewConfiguration provides customViewConfig) {
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route
            val hasBottomNavigation = currentRoute == Screen.MainShell.route && !themeState.hideNavTabs
            val isJamScreen = currentRoute == Screen.Jam.route || currentRoute?.startsWith("jam") == true
            val isWebLoginScreen = currentRoute == Screen.SpotifyLogin.route ||
                currentRoute == Screen.SpotifyTokenImport.route ||
                currentRoute == Screen.YouTubeLogin.route

            val artworkVm: ArtworkViewModel = hiltViewModel()
            val artworkCellular by artworkVm.isCellular.collectAsStateWithLifecycle()

            CompositionLocalProvider(
                LocalArtworkViewModel provides artworkVm,
                LocalArtworkCellular provides artworkCellular,
                // Puts a close button beside Search in LastWave's headers so the
                // user can leave the Music tab for MUVI's other tabs.
                LocalMusicExitAction provides onExit,
            ) {
                PlayerHost(
                    hasBottomNavigation = hasBottomNavigation,
                    material3NavigationEnabled = themeState.md3NavBar,
                    hideMiniPlayer = isJamScreen,
                    webContentScreen = isWebLoginScreen,
                ) {
                    LastWaveNavHost(navController)
                }
            }
        }
    }
}
