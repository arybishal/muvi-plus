package com.muvi.player

import android.app.Application
import com.muvi.core.data.MediaRepository
import com.muvi.core.datastore.MuviPreferences
import com.muvi.feature.downloader.DownloadManager
import com.muvi.feature.music.playback.MusicPlaybackController

class MuviApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.music.connect()
    }
}

class AppContainer(context: Application) {
    val preferences = MuviPreferences(context)
    val mediaRepository = MediaRepository(context)
    val music = MusicPlaybackController(context)
    val downloads = DownloadManager(context, mediaRepository)
}