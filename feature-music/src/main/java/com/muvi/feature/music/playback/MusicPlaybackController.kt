package com.muvi.feature.music.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.muvi.core.model.MusicItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MusicPlaybackState(
    val queue: List<MusicItem> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
) {
    val current: MusicItem? get() = queue.getOrNull(currentIndex)
}

class MusicPlaybackController(private val context: Context) {
    private var controller: MediaController? = null
    private var pendingPlay: Pair<List<MusicItem>, Int>? = null
    private val _state = MutableStateFlow(MusicPlaybackState())
    val state: StateFlow<MusicPlaybackState> = _state.asStateFlow()

    fun connect() {
        if (controller != null) return
        val token = SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            runCatching {
                val c = future.get()
                controller = c
                c.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) { publish() }
                })
                publish()
                pendingPlay?.let { (items, index) -> pendingPlay = null; play(items, index) }
            }
        }, MoreExecutors.directExecutor())
    }

    fun play(items: List<MusicItem>, index: Int) {
        val c = controller
        if (c == null) {
            pendingPlay = items to index
            _state.value = _state.value.copy(queue = items, currentIndex = index)
            connect()
            return
        }
        val mediaItems = items.map {
            val uri = Uri.parse(it.uri).let { u -> if (u.scheme == "file" && (u.path?.startsWith("/") == true)) Uri.fromFile(java.io.File(u.path!!)) else u }
            MediaItem.Builder()
                .setMediaId(it.id)
                .setUri(uri)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).setArtist(it.artist).setAlbumTitle(it.album).build())
                .build()
        }
        _state.value = _state.value.copy(queue = items, currentIndex = index)
        c.setMediaItems(mediaItems, index, 0L)
        c.prepare()
        c.play()
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    fun next() { controller?.seekToNextMediaItem() }
    fun previous() { controller?.seekToPreviousMediaItem() }
    fun seekTo(positionMs: Long) { controller?.seekTo(positionMs) }

    fun refreshProgress() {
        val c = controller ?: return
        _state.value = _state.value.copy(
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = c.duration.takeIf { it > 0 } ?: (_state.value.current?.durationMs ?: 0L),
            currentIndex = c.currentMediaItemIndex.takeIf { it >= 0 } ?: _state.value.currentIndex
        )
    }

    private fun publish() {
        val c = controller ?: return
        val idx = c.currentMediaItemIndex.takeIf { it >= 0 } ?: _state.value.currentIndex
        _state.value = _state.value.copy(
            currentIndex = idx,
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = c.duration.takeIf { it > 0 } ?: (_state.value.current?.durationMs ?: 0L),
        )
    }

    fun release() {
        controller?.release()
        controller = null
    }
}
