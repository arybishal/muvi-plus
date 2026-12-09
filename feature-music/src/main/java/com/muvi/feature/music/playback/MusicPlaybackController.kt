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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class MusicPlaybackState(
    val queue: List<MusicItem> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1.0f,
) {
    val current: MusicItem? get() = queue.getOrNull(currentIndex)
}

/** A running sleep timer. [fading] means the volume is going down now. */
data class SleepTimerState(
    val endsAtMs: Long = 0L,
    val fading: Boolean = false,
) {
    val active: Boolean get() = endsAtMs > 0L
}

class MusicPlaybackController(private val context: Context) {
    private var controller: MediaController? = null
    private val timerScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var sleepJob: Job? = null
    private val _sleep = MutableStateFlow(SleepTimerState())
    val sleep: StateFlow<SleepTimerState> = _sleep.asStateFlow()
    private val fadeMs = 20_000L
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
        val mediaItems = items.map { toMediaItem(it) }
        _state.value = _state.value.copy(queue = items, currentIndex = index)
        c.setMediaItems(mediaItems, index, 0L)
        c.prepare()
        c.play()
    }

    /** Puts [item] right after the track that plays now. */
    fun playNext(item: MusicItem) = insertInQueue(item, afterCurrent = true)

    /** Puts [item] at the end of the queue. */
    fun addToQueue(item: MusicItem) = insertInQueue(item, afterCurrent = false)

    private fun insertInQueue(item: MusicItem, afterCurrent: Boolean) {
        val c = controller
        if (c == null || c.mediaItemCount == 0) {
            play(listOf(item), 0)
            return
        }
        val queue = _state.value.queue.toMutableList()
        val at = if (afterCurrent) {
            (c.currentMediaItemIndex + 1).coerceIn(0, c.mediaItemCount)
        } else {
            c.mediaItemCount
        }
        c.addMediaItem(at, toMediaItem(item))
        queue.add(at.coerceIn(0, queue.size), item)
        _state.value = _state.value.copy(queue = queue)
    }

    private fun toMediaItem(item: MusicItem): MediaItem {
        val uri = Uri.parse(item.uri).let { u -> if (u.scheme == "file" && (u.path?.startsWith("/") == true)) Uri.fromFile(java.io.File(u.path!!)) else u }
        return MediaItem.Builder()
            .setMediaId(item.id)
            .setUri(uri)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).setArtist(item.artist).setAlbumTitle(item.album).build())
            .build()
    }

    fun playAt(index: Int) {
        val c = controller ?: return
        if (index in _state.value.queue.indices) {
            c.seekToDefaultPosition(index)
            c.play()
        }
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    fun next() { controller?.seekToNextMediaItem() }
    fun previous() { controller?.seekToPreviousMediaItem() }
    fun seekTo(positionMs: Long) { controller?.seekTo(positionMs) }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        controller?.setPlaybackSpeed(clamped)
        _state.value = _state.value.copy(playbackSpeed = clamped)
    }

    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        val currentQueue = _state.value.queue
        if (index !in currentQueue.indices) return
        if (currentQueue.size <= 1) {
            clearQueue()
            return
        }
        c.removeMediaItem(index)
        val updated = currentQueue.toMutableList().apply { removeAt(index) }
        val newIdx = c.currentMediaItemIndex.takeIf { it in updated.indices } ?: 0
        _state.value = _state.value.copy(queue = updated, currentIndex = newIdx)
    }

    fun clearQueue() {
        controller?.stop()
        controller?.clearMediaItems()
        _state.value = MusicPlaybackState()
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
        publish()
    }

    fun cycleRepeatMode() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        publish()
    }

    fun refreshProgress() {
        val c = controller ?: return
        _state.value = _state.value.copy(
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = c.duration.takeIf { it > 0 } ?: (_state.value.current?.durationMs ?: 0L),
            currentIndex = c.currentMediaItemIndex.takeIf { it >= 0 } ?: _state.value.currentIndex,
            shuffleEnabled = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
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
            shuffleEnabled = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
        )
    }

    /** Pauses playback after [minutes], with a 20 second fade at the end. */
    fun startSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        val totalMs = minutes * 60_000L
        val deadline = System.currentTimeMillis() + totalMs
        _sleep.value = SleepTimerState(endsAtMs = deadline)
        sleepJob = timerScope.launch {
            while (true) {
                val left = deadline - System.currentTimeMillis()
                if (left <= fadeMs) break
                _sleep.value = SleepTimerState(endsAtMs = deadline)
                delay(1_000)
            }
            _sleep.value = SleepTimerState(endsAtMs = deadline, fading = true)
            val steps = 20
            for (step in 1..steps) {
                controller?.setVolume(1f - step / steps.toFloat())
                delay(fadeMs / steps)
            }
            controller?.pause()
            controller?.setVolume(1f)
            _sleep.value = SleepTimerState()
        }
    }

    fun cancelSleepTimer() {
        sleepJob?.cancel()
        sleepJob = null
        controller?.setVolume(1f)
        _sleep.value = SleepTimerState()
    }

    fun release() {
        sleepJob?.cancel()
        controller?.release()
        controller = null
    }
}
