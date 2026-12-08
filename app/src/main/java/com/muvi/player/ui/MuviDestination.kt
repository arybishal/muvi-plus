package com.muvi.player.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector

enum class MuviDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    Home("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
    Video("video", "Video", Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary),
    Music("music", "Music", Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic),
    Library("library", "Library", Icons.Filled.Download, Icons.Outlined.Download),
    Settings("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings);
}
