package com.muvi.player

import android.app.Application
import com.muvi.core.data.MediaRepository
import com.muvi.core.datastore.MuviPreferences
import com.muvi.feature.downloader.engine.DownloadEngineHolder
import com.muvi.feature.downloader.engine.MediaEngine
import com.muvi.feature.music.playback.MusicPlaybackController

class MuviApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.music.connect()
        DownloadEngineHolder.engine = container.downloads
    }
}

class AppContainer(context: Application) {
    val preferences = MuviPreferences(context)
    val mediaRepository = MediaRepository(context)
    val music = MusicPlaybackController(context)
    val downloads = MediaEngine(context, mediaRepository)
}
