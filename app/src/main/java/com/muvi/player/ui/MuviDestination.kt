package com.muvi.player.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.ui.graphics.vector.ImageVector

enum class MuviDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    // Home first (prototype lock 2026-12-27); routes kept stable so saved
    // tab state/deep links from older versions still resolve.
    Home("videos", "Home", Icons.Filled.Home, Icons.Outlined.Home),
    Downloads("downloads", "Downloads", Icons.Filled.Download, Icons.Outlined.Download),
    Folders("library", "Folders", Icons.Filled.Folder, Icons.Outlined.Folder),
    Settings("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings);
}
