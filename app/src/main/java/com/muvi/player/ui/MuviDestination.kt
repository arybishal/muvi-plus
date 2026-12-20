package com.muvi.player.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector

enum class MuviDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    Downloads("downloads", "Downloads", Icons.Filled.Download, Icons.Outlined.Download),
    Videos("videos", "Videos", Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary),
    Library("library", "Library", Icons.Filled.Folder, Icons.Outlined.Folder),
    Settings("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings);
}
