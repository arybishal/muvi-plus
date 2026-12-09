package com.muvi.player

import android.app.Application
import com.muvi.core.data.MediaRepository
import com.muvi.core.datastore.MuviPreferences
import com.muvi.feature.downloader.engine.MediaEngine

/** Manual dependency holder for the MUVI modules that do not use Hilt. */
class AppContainer(context: Application) {
    val preferences = MuviPreferences(context)
    val mediaRepository = MediaRepository(context)
    val downloads = MediaEngine(context, mediaRepository)
}
