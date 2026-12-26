package com.muvi.feature.video

// Parser lives in core:common so Library/Downloads show the same clean
// titles as Videos (v1.0.13 Library showed raw dotted file names).
internal typealias CleanTitle = com.muvi.core.common.CleanTitle

internal fun parseCleanTitle(rawName: String, folder: String? = null): CleanTitle =
    com.muvi.core.common.parseCleanTitle(rawName, folder)
