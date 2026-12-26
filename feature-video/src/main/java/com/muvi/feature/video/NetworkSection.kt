package com.muvi.feature.video

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muvi.core.data.MediaRepository
import com.muvi.core.model.NetworkProtocol
import com.muvi.core.model.NetworkServer
import com.muvi.core.model.RemoteEntry
import com.muvi.designsystem.components.MuviGlassSwitch
import com.muvi.designsystem.components.MuviEmptyState
import com.muvi.designsystem.components.MuviFilterChip
import com.muvi.designsystem.components.MuviSurfaceCard
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviRadius
import com.muvi.designsystem.theme.MuviSpacing
import kotlinx.coroutines.launch

@Composable
fun NetworkSection(repository: MediaRepository, onPlay: (String) -> Unit, modifier: Modifier = Modifier) {
    var servers by remember { mutableStateOf<List<NetworkServer>>(emptyList()) }
    var tick by remember { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<NetworkServer?>(null) }
    var openServer by remember { mutableStateOf<NetworkServer?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(tick) { servers = repository.networkServers() }

    val current = openServer
    if (current != null) {
        ServerBrowser(
            repository = repository,
            server = current,
            onPlay = onPlay,
            onBack = { openServer = null },
            onNotice = { notice = it },
            modifier = modifier
        )
    } else {
        Column(modifier = modifier.fillMaxSize()) {
            NetworkHeader(count = servers.size, onAdd = { showAdd = true })

            if (servers.isEmpty()) {
                Box(modifier = Modifier.padding(horizontal = MuviSpacing.md)) {
                    MuviSurfaceCard {
                        MuviEmptyState(
                            icon = Icons.Outlined.Storage,
                            title = "No servers yet",
                            message = "Add a NAS, a router drive or a computer on your network. SMB, FTP, FTPS and SFTP are supported."
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = MuviSpacing.md, vertical = MuviSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)
                ) {
                    items(servers, key = { it.id }) { server ->
                        ServerRow(
                            server = server,
                            onOpen = { openServer = server },
                            onDelete = { pendingDelete = server }
                        )
                    }
                    item { Spacer(Modifier.height(76.dp)) }
                }
            }
        }
    }

    if (showAdd) {
        AddServerDialog(
            onDismiss = { showAdd = false },
            onSave = { server ->
                scope.launch {
                    repository.saveNetworkServer(server)
                    showAdd = false
                    tick++
                }
            }
        )
    }

    pendingDelete?.let { server ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove server?") },
            text = { Text("${server.name} is removed from this list. Files on the server are not touched.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        repository.deleteNetworkServer(server.id)
                        pendingDelete = null
                        tick++
                    }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }

    notice?.let { message ->
        AlertDialog(
            onDismissRequest = { notice = null },
            title = { Text("Could not open") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { notice = null }) { Text("OK") } }
        )
    }
}

@Composable
private fun NetworkHeader(count: Int, onAdd: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = MuviSpacing.md, end = MuviSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Network",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MuviColors.TextPrimary
            )
            Text(
                text = if (count == 0) "No servers saved" else "$count ${if (count == 1) "server" else "servers"}",
                style = MaterialTheme.typography.bodySmall,
                color = MuviColors.TextSecondary
            )
        }
        Surface(
            shape = RoundedCornerShape(MuviRadius.pill),
            color = MuviColors.Accent.copy(alpha = 0.92f),
            modifier = Modifier.clip(RoundedCornerShape(MuviRadius.pill)).clickable(onClick = onAdd)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add server", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
        }
    }
    Spacer(Modifier.height(MuviSpacing.sm))
}

@Composable
private fun ServerRow(server: NetworkServer, onOpen: () -> Unit, onDelete: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(MuviRadius.md),
        color = MuviColors.Surface,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(MuviRadius.md)).clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(38.dp).clip(CircleShape).background(MuviColors.Accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Storage, contentDescription = null, tint = MuviColors.Accent, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = server.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MuviColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${server.protocol.label} · ${server.host}:${server.port}" +
                        if (server.anonymous) " · guest" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MuviColors.TextMuted
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.Delete, contentDescription = "Remove server", tint = MuviColors.TextMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ServerBrowser(
    repository: MediaRepository,
    server: NetworkServer,
    onPlay: (String) -> Unit,
    onBack: () -> Unit,
    onNotice: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var path by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<RemoteEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    // One back press = one folder up; at the server root, back to the server list.
    BackHandler {
        if (path.isNotEmpty()) path = parentOf(path) else onBack()
    }

    LaunchedEffect(server.id, path) {
        loading = true
        error = null
        NetworkBrowser.list(server, path).fold(
            onSuccess = { entries = it },
            onFailure = { entries = emptyList(); error = it.message ?: it.javaClass.simpleName }
        )
        loading = false
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = MuviSpacing.sm, end = MuviSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { if (path.isNotEmpty()) path = parentOf(path) else onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back one step", tint = MuviColors.TextSecondary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = server.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MuviColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (path.isEmpty()) "/" else "/$path",
                    style = MaterialTheme.typography.bodySmall,
                    color = MuviColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (path.isNotEmpty()) {
                IconButton(onClick = { path = parentOf(path) }) {
                    Icon(Icons.Outlined.ArrowUpward, contentDescription = "Go up one folder", tint = MuviColors.TextSecondary)
                }
            }
        }
        Spacer(Modifier.height(MuviSpacing.xs))

        when {
            loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MuviColors.Accent)
            }

            error != null -> Box(modifier = Modifier.padding(horizontal = MuviSpacing.md)) {
                MuviSurfaceCard {
                    MuviEmptyState(
                        icon = Icons.Outlined.Storage,
                        title = "Could not connect",
                        message = error ?: "Unknown problem",
                        action = {
                            TextButton(onClick = { path = path }) { Text("Try again") }
                        }
                    )
                }
            }

            entries.isEmpty() -> Box(modifier = Modifier.padding(horizontal = MuviSpacing.md)) {
                MuviSurfaceCard {
                    MuviEmptyState(
                        icon = Icons.Outlined.Folder,
                        title = "This folder is empty",
                        message = "Go up a folder, or check the account rights on the server."
                    )
                }
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = MuviSpacing.md, vertical = MuviSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)
            ) {
                items(entries, key = { it.path }) { entry ->
                    RemoteEntryRow(
                        entry = entry,
                        onOpenFolder = { path = entry.path },
                        onPlayFile = {
                            scope.launch {
                                val folder = "Network · ${server.name}"
                                val id = repository.addRemoteVideo(
                                    entry.name,
                                    NetworkBrowser.playUrl(server, entry.path),
                                    folder
                                )
                                if (id != null) onPlay(id) else onNotice("This file could not be added.")
                            }
                        }
                    )
                }
                item { Spacer(Modifier.height(76.dp)) }
            }
        }
    }
}

@Composable
private fun RemoteEntryRow(entry: RemoteEntry, onOpenFolder: () -> Unit, onPlayFile: () -> Unit) {
    val playable = isVideoFile(entry.name)
    Surface(
        shape = RoundedCornerShape(MuviRadius.md),
        color = MuviColors.Surface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MuviRadius.md))
            .clickable(enabled = entry.isDirectory || playable) {
                if (entry.isDirectory) onOpenFolder() else onPlayFile()
            }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (entry.isDirectory) Icons.Outlined.Folder else Icons.Outlined.Movie,
                contentDescription = null,
                tint = when {
                    entry.isDirectory -> MuviColors.Accent
                    playable -> MuviColors.TextSecondary
                    else -> MuviColors.TextMuted.copy(alpha = 0.5f)
                },
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (entry.isDirectory || playable) MuviColors.TextPrimary else MuviColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!entry.isDirectory) {
                    Text(
                        text = if (playable) remoteSize(entry.sizeBytes) else "Not a video file",
                        style = MaterialTheme.typography.bodySmall,
                        color = MuviColors.TextMuted
                    )
                }
            }
            if (!entry.isDirectory && playable) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MuviColors.Accent, modifier = Modifier.size(20.dp))
            }
        }
    }
}

private fun remoteSize(bytes: Long): String = when {
    bytes <= 0L -> "Unknown size"
    bytes >= 1_073_741_824L -> "%.1f GB".format(bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> "%.0f MB".format(bytes / 1_048_576.0)
    else -> "%d KB".format((bytes / 1024).coerceAtLeast(1))
}

@Composable
private fun AddServerDialog(onDismiss: () -> Unit, onSave: (NetworkServer) -> Unit) {
    var protocol by remember { mutableStateOf(NetworkProtocol.SMB) }
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf(NetworkProtocol.SMB.defaultPort.toString()) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var anonymous by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a new server") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MuviSpacing.sm)) {
                Row(horizontalArrangement = Arrangement.spacedBy(MuviSpacing.sm)) {
                    NetworkProtocol.entries.forEach { option ->
                        MuviFilterChip(
                            label = option.label,
                            selected = protocol == option,
                            onClick = {
                                protocol = option
                                // Each protocol has its own default port; move to it when switching.
                                port = option.defaultPort.toString()
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it; problem = null },
                    label = { Text("Host or IP") },
                    placeholder = { Text(if (protocol == NetworkProtocol.SMB) "192.168.1.10 or nas.local" else "192.168.1.10") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(MuviSpacing.sm)) {
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it.filter(Char::isDigit).take(5) },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.width(110.dp)
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Anonymous access", style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextPrimary)
                        Text("No user name or password", style = MaterialTheme.typography.bodySmall, color = MuviColors.TextMuted)
                    }
                    MuviGlassSwitch(checked = anonymous, onCheckedChange = { anonymous = it; problem = null })
                }
                if (!anonymous) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it; problem = null },
                        label = { Text("User name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; problem = null },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                problem?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    host.isBlank() -> problem = "Enter the server address."
                    (port.toIntOrNull() ?: 0) !in 1..65535 -> problem = "Enter a port between 1 and 65535."
                    !anonymous && username.isBlank() -> problem = "Enter a user name, or turn on anonymous access."
                    else -> onSave(
                        NetworkServer(
                            name = name.trim().ifBlank { host.trim() },
                            protocol = protocol,
                            host = host.trim(),
                            port = port.toInt(),
                            username = username.trim(),
                            password = password,
                            anonymous = anonymous
                        )
                    )
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
