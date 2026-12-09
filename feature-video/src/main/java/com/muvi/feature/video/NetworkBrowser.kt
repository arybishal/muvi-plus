package com.muvi.feature.video

import com.muvi.core.model.NetworkProtocol
import com.muvi.core.model.NetworkServer
import com.muvi.core.model.RemoteEntry
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPSClient
import java.net.URLEncoder
import java.util.Properties
import java.util.Vector
import jcifs.CIFSContext
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbFile

/** Video files we will try to play from a network folder. */
internal val NetworkVideoExtensions = setOf(
    "mp4", "mkv", "avi", "mov", "webm", "ts", "m2ts", "m4v", "wmv", "flv", "mpg", "mpeg", "3gp", "ogv"
)

internal fun isVideoFile(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase() in NetworkVideoExtensions

internal fun joinRemote(parent: String, child: String): String {
    val base = parent.trim('/')
    return if (base.isEmpty()) child.trimStart('/') else "$base/${child.trimStart('/')}"
}

internal fun parentOf(path: String): String {
    val clean = path.trim('/')
    return if ('/' in clean) clean.substringBeforeLast('/') else ""
}

internal fun encodeUrlPart(value: String): String =
    runCatching { URLEncoder.encode(value, "UTF-8").replace("+", "%20") }.getOrDefault(value)

/**
 * Lists folders and files on a saved server and builds the URL libVLC needs to play a file.
 * Every call opens a fresh connection and closes it again.
 */
internal object NetworkBrowser {

    suspend fun list(server: NetworkServer, path: String): Result<List<RemoteEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val entries = when (server.protocol) {
                NetworkProtocol.FTP -> listFtp(server, path, secure = false)
                NetworkProtocol.FTPS -> listFtp(server, path, secure = true)
                NetworkProtocol.SFTP -> listSftp(server, path)
                NetworkProtocol.SMB -> listSmb(server, path)
            }
            entries.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        }
    }

    fun playUrl(server: NetworkServer, path: String): String {
        val user = if (server.anonymous) "anonymous" else server.username
        val pass = if (server.anonymous) "guest" else server.password
        val credentials = if (user.isBlank()) "" else "$user:${encodeUrlPart(pass)}@"
        val clean = path.trim('/')
        return when (server.protocol) {
            NetworkProtocol.FTP -> "ftp://${user.ifBlank { "anonymous" }}:${encodeUrlPart(pass)}@${server.host}:${server.port}/$clean"
            NetworkProtocol.FTPS -> "ftps://${user.ifBlank { "anonymous" }}:${encodeUrlPart(pass)}@${server.host}:${server.port}/$clean"
            NetworkProtocol.SFTP -> "sftp://$credentials${server.host}:${server.port}/$clean"
            NetworkProtocol.SMB -> "smb://$credentials${server.host}/$clean"
        }
    }

    private fun listFtp(server: NetworkServer, path: String, secure: Boolean): List<RemoteEntry> {
        val client: FTPClient = if (secure) FTPSClient("TLS", false) else FTPClient()
        client.connectTimeout = 12_000
        client.defaultTimeout = 12_000
        client.connect(server.host, server.port)
        try {
            if (client is FTPSClient) {
                runCatching { client.execPBSZ(0L) }
                runCatching { client.execPROT("P") }
            }
            val user = if (server.anonymous) "anonymous" else server.username
            val pass = if (server.anonymous) "anonymous@" else server.password
            if (!client.login(user, pass)) throw IllegalStateException("The server refused the login.")
            client.enterLocalPassiveMode()
            runCatching { client.setAutodetectUTF8(true) }
            runCatching { client.setControlEncoding("UTF-8") }
            val dir = path.trim('/').let { if (it.isEmpty()) "/" else "/$it" }

            val listed = runCatching { client.mlistDir(dir) }.getOrNull()
                ?.map { file ->
                    RemoteEntry(
                        name = file.name,
                        path = joinRemote(path, file.name),
                        isDirectory = file.isDirectory,
                        sizeBytes = file.size
                    )
                }
                .orEmpty()
            val entries = if (listed.isNotEmpty()) listed else client.listFiles(dir).map { file ->
                RemoteEntry(
                    name = file.name,
                    path = joinRemote(path, file.name),
                    isDirectory = file.isDirectory,
                    sizeBytes = file.size
                )
            }
            return entries.filter { it.name != "." && it.name != ".." }
        } finally {
            runCatching { client.logout() }
            runCatching { client.disconnect() }
        }
    }

    private fun listSftp(server: NetworkServer, path: String): List<RemoteEntry> {
        val jsch = JSch()
        val user = if (server.anonymous) "anonymous" else server.username.ifBlank { "root" }
        val session = jsch.getSession(user, server.host, server.port)
        if (!server.anonymous) session.setPassword(server.password)
        session.setConfig(Properties().apply {
            put("StrictHostKeyChecking", "no")
            put("PreferredAuthentications", if (server.anonymous) "none,password,publickey" else "password,keyboard-interactive,publickey")
        })
        session.connect(12_000)
        try {
            val channel = session.openChannel("sftp") as ChannelSftp
            channel.connect(12_000)
            try {
                @Suppress("UNCHECKED_CAST")
                val listed = channel.ls("/${path.trim('/')}") as Vector<ChannelSftp.LsEntry>
                return listed
                    .filter { it.filename != "." && it.filename != ".." }
                    .map { entry ->
                        RemoteEntry(
                            name = entry.filename,
                            path = joinRemote(path, entry.filename),
                            isDirectory = entry.attrs.isDir,
                            sizeBytes = entry.attrs.size
                        )
                    }
            } finally {
                runCatching { channel.disconnect() }
            }
        } finally {
            runCatching { session.disconnect() }
        }
    }

    private fun listSmb(server: NetworkServer, path: String): List<RemoteEntry> {
        val properties = Properties().apply {
            setProperty("jcifs.smb.client.enableSMB2", "true")
            setProperty("jcifs.smb.client.dfs.disabled", "false")
            setProperty("jcifs.smb.client.responseTimeout", "12000")
            setProperty("jcifs.smb.client.soTimeout", "12000")
        }
        val base = BaseContext(PropertyConfiguration(properties))
        val context: CIFSContext = if (server.anonymous) {
            base.withAnonymousCredentials()
        } else {
            base.withCredentials(NtlmPasswordAuthenticator("", server.username, server.password))
        }
        val clean = path.trim('/')
        val url = if (clean.isEmpty()) "smb://${server.host}/" else "smb://${server.host}/$clean"
        val listed = SmbFile(url, context).listFiles()
        return listed
            .filter { it.name != "." && it.name != ".." }
            .map { file ->
                val name = file.name.trimEnd('/')
                RemoteEntry(
                    name = name,
                    path = joinRemote(path, name),
                    isDirectory = file.isDirectory,
                    sizeBytes = runCatching { file.length() }.getOrDefault(0L)
                )
            }
    }
}
