package com.muvi.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** One downloadable asset attached to a GitHub release. */
data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long = 0L,
)

/** A newer app release found on GitHub. [apkUrl] is blank when the release has no APK asset. */
data class AppRelease(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val pageUrl: String,
    val apkName: String = "",
    val apkSizeBytes: Long = 0L,
)

/**
 * Low-level GitHub-release update primitives: check, download, install.
 * UI/state lives in [UpdateController]; this object stays stateless.
 */
object AppUpdate {
    const val DEFAULT_REPO = "arybishal/muvi-plus"

    /**
     * Fetches the latest release of [repo] ("owner/name") and returns it only
     * when it is newer than [currentVersion]; null when already up to date.
     * The APK asset matching this device's ABI is chosen when several exist.
     */
    suspend fun check(repo: String, currentVersion: String): Result<AppRelease?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL("https://api.github.com/repos/$repo/releases/latest")
                    .openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "MUVI-Update")
                }
                try {
                    conn.connect()
                    if (conn.responseCode != 200) {
                        error("Update check failed (HTTP ${conn.responseCode})")
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    val version = json.optString("tag_name", "").trim()
                        .removePrefix("v").removePrefix("V")
                    if (version.isBlank() || !isNewerVersion(version, currentVersion)) {
                        return@runCatching null
                    }
                    val assets = parseAssets(json)
                    val apk = pickApkAsset(assets, Build.SUPPORTED_ABIS.toList())
                    AppRelease(
                        version = version,
                        notes = json.optString("body", "").trim(),
                        apkUrl = apk?.downloadUrl ?: "",
                        pageUrl = json.optString(
                            "html_url",
                            "https://github.com/$repo/releases/latest",
                        ),
                        apkName = apk?.name ?: "",
                        apkSizeBytes = apk?.sizeBytes ?: 0L,
                    )
                } finally {
                    conn.disconnect()
                }
            }
        }

    /**
     * Downloads the release APK into cacheDir/updates, reporting 0..100
     * progress (-1 when the server sends no content length).
     */
    suspend fun download(
        context: Context,
        release: AppRelease,
        onProgress: (Int) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (release.apkUrl.isBlank()) error("No APK found in the latest release.")
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val safeName = release.apkName
                .takeIf { it.endsWith(".apk", ignoreCase = true) }
                ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
                ?: "muvi-${release.version}.apk"
            val file = File(dir, safeName)
            val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "MUVI-Update")
            }
            try {
                conn.connect()
                if (conn.responseCode != 200) {
                    error("Download failed (HTTP ${conn.responseCode})")
                }
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        var last = -2
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            read += n
                            val pct = if (total > 0) ((read * 100) / total).toInt() else -1
                            if (pct != last) {
                                last = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
            if (file.length() == 0L) error("Downloaded update file is empty.")
            file
        }
    }

    /** True when Android will let this app hand an APK to the package installer. */
    fun canInstallPackages(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** Opens the system "install unknown apps" screen for this app. */
    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** Hands [file] to the system package installer (same signing key installs over the old app). */
    fun install(context: Context, file: File) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /** Minimal popup lines: added features only, one line each, no heading. */
    fun minimalFeatureLines(notes: String, max: Int = 6): List<String> =
        notes.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.removePrefix("- ").removePrefix("* ")
                .replace(Regex("^\\d+[.)]\\s*"), "") }
            .filterNot {
                val l = it.lowercase()
                l.startsWith("installs over") || l.contains("key feature") ||
                    l.startsWith("phones use") || l.startsWith("everything else")
            }
            .map { line ->
                // Bold lead-in is the feature; drop the long explanation.
                val bold = Regex("\\*\\*(.+?)\\*\\*").find(line)?.groupValues?.get(1)
                (bold ?: line.substringBefore(" — ").substringBefore(" - "))
                    .replace("**", "").replace("`", "").trim().trimEnd('.', ':')
            }
            .filter { it.length in 3..90 }
            .distinct().take(max).toList()

    private fun parseAssets(json: JSONObject): List<ReleaseAsset> {
        val array = json.optJSONArray("assets") ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val asset = array.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                val url = asset.optString("browser_download_url", "")
                if (name.isNotBlank() && url.isNotBlank()) {
                    add(ReleaseAsset(name, url, asset.optLong("size", 0L)))
                }
            }
        }
    }

    // ---- Pure logic (unit-tested) ----

    /** True when [latest] is a strictly newer version than [current]. */
    fun isNewerVersion(latest: String, current: String): Boolean =
        compareVersions(latest, current) > 0

    /**
     * Semver-ish comparison: numeric core segments first ("1.10" > "1.9",
     * missing segments are 0), then a release beats its pre-releases
     * ("1.0.0" > "1.0.0-beta.2"). Leading "v" and "+build" metadata are ignored.
     */
    fun compareVersions(a: String, b: String): Int {
        val (coreA, preA) = parseVersion(a)
        val (coreB, preB) = parseVersion(b)
        for (i in 0 until maxOf(coreA.size, coreB.size)) {
            val diff = coreA.getOrElse(i) { 0 }.compareTo(coreB.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        if (preA.isEmpty() && preB.isEmpty()) return 0
        if (preA.isEmpty()) return 1 // release > pre-release
        if (preB.isEmpty()) return -1
        for (i in 0 until maxOf(preA.size, preB.size)) {
            val partA = preA.getOrNull(i) ?: return -1 // shorter pre-release is older
            val partB = preB.getOrNull(i) ?: return 1
            val numA = partA.toLongOrNull()
            val numB = partB.toLongOrNull()
            val diff = when {
                numA != null && numB != null -> numA.compareTo(numB)
                numA != null -> -1 // numeric identifiers sort before alphanumeric
                numB != null -> 1
                else -> partA.compareTo(partB)
            }
            if (diff != 0) return diff
        }
        return 0
    }

    private fun parseVersion(raw: String): Pair<List<Int>, List<String>> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore('+')
        val core = cleaned.substringBefore('-')
        val preRelease = cleaned.substringAfter('-', "")
        val coreParts = core.split('.').map { segment ->
            segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
        val preParts = if (preRelease.isBlank()) emptyList()
        else preRelease.split('.').filter { it.isNotBlank() }
        return coreParts to preParts
    }

    /**
     * Picks the APK asset for this device: exact ABI match (in
     * [supportedAbis] preference order) first, then a universal/no-ABI APK,
     * then any APK. Returns null when the release has no APK asset.
     */
    fun pickApkAsset(assets: List<ReleaseAsset>, supportedAbis: List<String>): ReleaseAsset? {
        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apks.isEmpty()) return null
        for (abi in supportedAbis) {
            apks.firstOrNull { assetAbi(it.name) == abi.lowercase() }?.let { return it }
        }
        apks.firstOrNull { assetAbi(it.name) == null }?.let { return it }
        return apks.first()
    }

    /** ABI named in an asset file name, or null for universal/unlabelled APKs. */
    private fun assetAbi(fileName: String): String? {
        val name = fileName.lowercase()
        return when {
            "arm64" in name -> "arm64-v8a"
            "armeabi" in name || "arm-v7" in name || "armv7" in name -> "armeabi-v7a"
            "x86_64" in name || "x86-64" in name || "x64" in name -> "x86_64"
            "x86" in name -> "x86"
            else -> null // "universal", "all", or no ABI label
        }
    }
}

/**
 * Drop-in launch behaviour: silently checks for an update (throttled) and
 * shows [UpdateAvailableDialog] when a new, not-yet-dismissed release exists.
 * Call once from the app root, inside the theme.
 */
@Composable
fun MuviUpdateHost(checker: UpdateController) {
    val state by checker.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    LaunchedEffect(checker) { checker.checkOnLaunch() }

    // Later hides for this session only; Skip persists per version.
    var laterVersion by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<String?>(null)
    }
    val release = when (val s = state) {
        is UpdateState.Available -> if (s.dismissed) null else s.release
        is UpdateState.Downloading -> s.release
        is UpdateState.Installing -> s.release
        is UpdateState.Failed -> s.release
        else -> null
    } ?: return
    if (state is UpdateState.Available && laterVersion == release.version) return

    UpdateAvailableDialog(
        state = state,
        currentVersion = checker.currentVersion,
        onDownloadAndInstall = { scope.launch { checker.downloadAndInstall(release) } },
        onDismiss = { laterVersion = release.version },
        onSkip = { scope.launch { checker.dismiss(release) } },
    )
}

/** "Update available" popup with release notes and in-app download/install. */
@Composable
fun UpdateAvailableDialog(
    state: UpdateState,
    currentVersion: String,
    onDownloadAndInstall: () -> Unit,
    onDismiss: () -> Unit,
    onSkip: () -> Unit = onDismiss,
) {
    val release = when (state) {
        is UpdateState.Available -> state.release
        is UpdateState.Downloading -> state.release
        is UpdateState.Installing -> state.release
        is UpdateState.Failed -> state.release ?: return
        else -> return
    }
    val busy = state is UpdateState.Downloading || state is UpdateState.Installing

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Update available") },
        text = {
            Column {
                Text(
                    "MUVI Plus ${release.version} is available " +
                        "(you have $currentVersion).",
                    style = MaterialTheme.typography.bodyMedium,
                )
                AppUpdate.minimalFeatureLines(release.notes).forEach { line ->
                    Spacer(Modifier.height(6.dp))
                    Text(line, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                when (state) {
                    is UpdateState.Downloading -> {
                        Spacer(Modifier.height(14.dp))
                        if (state.progress >= 0) {
                            LinearProgressIndicator(
                                progress = { state.progress / 100f },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Downloading… ${state.progress}%",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Downloading…",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    is UpdateState.Installing -> {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "Download complete. Opening installer…",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    is UpdateState.Failed -> {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    else -> Unit
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDownloadAndInstall, enabled = !busy) {
                Text(
                    when {
                        state is UpdateState.Downloading -> "Downloading…"
                        state is UpdateState.Installing -> "Installing…"
                        release.apkUrl.isBlank() -> "Open release page"
                        else -> "Download & install"
                    },
                )
            }
        },
        dismissButton = {
            androidx.compose.foundation.layout.Row {
                TextButton(onClick = onSkip, enabled = !busy) { Text("Skip") }
                TextButton(onClick = onDismiss, enabled = !busy) { Text("Later") }
            }
        },
    )
}


/**
 * Launch-time update check used by MainActivity: throttled to once per
 * [THROTTLE_MS] via SharedPreferences, silent on error.
 *
 * ```
 * var updateInfo by remember { mutableStateOf<UpdateChecker.UpdateInfo?>(null) }
 * LaunchedEffect(Unit) {
 *     updateInfo = UpdateChecker.checkForUpdateThrottled(
 *         context, "arybishal/muvi-plus", BuildConfig.VERSION_NAME,
 *     )
 * }
 * updateInfo?.let { info ->
 *     UpdateAvailableDialog(info = info, onDismiss = { updateInfo = null })
 * }
 * ```
 */
object UpdateChecker {
    data class UpdateInfo(
        val versionName: String,
        val downloadUrl: String,
        val releaseNotes: String = "",
        val htmlUrl: String = "",
    )

    private const val PREFS_NAME = "muvi_update_check"
    private const val KEY_LAST_CHECK_MS = "last_check_epoch_ms"
    const val THROTTLE_MS = 12L * 60 * 60 * 1000 // 12 hours

    /**
     * Returns the newer release, or null when up to date, when the last
     * successful check was less than 12 hours ago (throttled), or on error.
     * The APK asset matching this device's ABI is picked (exact ABI, then
     * universal/unlabelled, then first .apk).
     */
    suspend fun checkForUpdateThrottled(
        context: Context,
        repo: String,
        currentVersion: String,
    ): UpdateInfo? {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastCheck = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
        if (System.currentTimeMillis() - lastCheck < THROTTLE_MS) return null

        val result = AppUpdate.check(repo, currentVersion)
        // Failure: stay silent and retry next launch. Success (update found
        // or up to date): the 12h throttle starts now.
        if (result.isFailure) return null
        prefs.edit().putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis()).apply()
        val release = result.getOrNull() ?: return null
        return UpdateInfo(
            versionName = release.version,
            downloadUrl = release.apkUrl,
            releaseNotes = release.notes,
            htmlUrl = release.pageUrl,
        )
    }
}

/**
 * "Update available" dialog for [UpdateChecker.UpdateInfo]: shows the new
 * version and release notes; the Update button downloads the APK in-app with
 * progress and launches the system installer (FileProvider authority
 * `<package>.fileprovider`), redirecting to the unknown-sources settings
 * screen first when install permission is missing. "Later" calls [onDismiss].
 */
@Composable
fun UpdateAvailableDialog(
    info: UpdateChecker.UpdateInfo,
    onDismiss: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(false)
    }
    var progress by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableIntStateOf(-1)
    }
    var error by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<String?>(null)
    }

    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = { Text("Update available") },
        text = {
            Column {
                Text(
                    "MUVI Plus ${info.versionName} is available.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                AppUpdate.minimalFeatureLines(info.releaseNotes).forEach { line ->
                    Spacer(Modifier.height(6.dp))
                    Text(line, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                if (downloading) {
                    Spacer(Modifier.height(14.dp))
                    if (progress >= 0) {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Downloading… $progress%",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        Text("Downloading…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                error?.let { message ->
                    Spacer(Modifier.height(14.dp))
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !downloading,
                onClick = {
                    error = null
                    when {
                        info.downloadUrl.isBlank() -> {
                            val page = info.htmlUrl.ifBlank {
                                "https://github.com/${AppUpdate.DEFAULT_REPO}/releases/latest"
                            }
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(page)),
                                )
                            }.onFailure { error = "Couldn't open the release page." }
                        }
                        !AppUpdate.canInstallPackages(context) -> {
                            error = "Allow MUVI Plus to install apps, then tap Update again."
                            runCatching { AppUpdate.openInstallPermissionSettings(context) }
                        }
                        else -> {
                            downloading = true
                            progress = -1
                            scope.launch {
                                val release = AppRelease(
                                    version = info.versionName,
                                    notes = info.releaseNotes,
                                    apkUrl = info.downloadUrl,
                                    pageUrl = info.htmlUrl,
                                )
                                AppUpdate.download(context, release) { progress = it }
                                    .onSuccess { file ->
                                        downloading = false
                                        runCatching { AppUpdate.install(context, file) }
                                            .onSuccess { onDismiss() }
                                            .onFailure {
                                                error = it.message
                                                    ?: "Couldn't start the installer."
                                            }
                                    }
                                    .onFailure {
                                        downloading = false
                                        error = it.message
                                            ?: "Download failed. Check your connection and retry."
                                    }
                            }
                        }
                    }
                },
            ) {
                Text(
                    when {
                        downloading -> "Downloading…"
                        info.downloadUrl.isBlank() -> "Open release page"
                        else -> "Update"
                    },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !downloading) { Text("Later") }
        },
    )
}
