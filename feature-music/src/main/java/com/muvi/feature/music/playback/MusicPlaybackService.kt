package com.muvi.feature.music.playback

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

class MusicPlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        AudioEffectsManager.attachContext(this)
        val exo = ExoPlayer.Builder(this).build()
        exo.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioEffectsManager.attachAudioSession(audioSessionId)
            }
        })
        if (exo.audioSessionId > 0) {
            AudioEffectsManager.attachAudioSession(exo.audioSessionId)
        }
        player = exo
        session = MediaSession.Builder(this, exo).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        AudioEffectsManager.release()
        session?.release()
        player?.release()
        session = null
        player = null
        super.onDestroy()
    }
}
