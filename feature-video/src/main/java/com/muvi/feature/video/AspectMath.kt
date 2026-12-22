package com.muvi.feature.video

import kotlin.math.max

/**
 * Pure aspect-ratio math for the player.
 *
 * Fill screen (cover) is applied as a graphics-layer scale on top of the
 * libVLC "best fit" rendering: best-fit letterboxes the whole video inside
 * the screen, then scaling the surface by [coverScaleFactor] makes the
 * smaller dimension exactly reach the screen edge while the larger
 * dimension overflows and is cropped by the parent. This is deterministic
 * and does not depend on libVLC's SURFACE_FIT_SCREEN semantics, which in
 * practice left black bars because applyVideoLayout reset the native
 * scale to 0 (fit-to-window) after setVideoScale.
 */

/** Display size of a video track after SAR and rotation are applied. */
internal fun displayVideoSize(
    width: Int,
    height: Int,
    sarNum: Int = 1,
    sarDen: Int = 1,
    orientation: Int = 0
): Pair<Int, Int> {
    if (width <= 0 || height <= 0) return 0 to 0
    var w = width
    var h = height
    // VLC orientations 5 and 6 are the 90/270 degree rotations.
    if (orientation == 5 || orientation == 6) {
        val tmp = w; w = h; h = tmp
    }
    if (sarNum > 0 && sarDen > 0 && sarNum != sarDen) {
        w = (w.toLong() * sarNum / sarDen).toInt().coerceAtLeast(1)
    }
    return w to h
}

/**
 * Factor to scale a best-fit (letterboxed) video by so it covers the
 * whole screen with no black bars and no distortion. Always >= 1;
 * 1 when the video already matches the screen ratio or sizes are unknown.
 */
internal fun coverScaleFactor(
    videoWidth: Int,
    videoHeight: Int,
    screenWidth: Int,
    screenHeight: Int
): Float {
    if (videoWidth <= 0 || videoHeight <= 0 || screenWidth <= 0 || screenHeight <= 0) {
        return 1f
    }
    val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
    val screenRatio = screenWidth.toFloat() / screenHeight.toFloat()
    val r = videoRatio / screenRatio
    return max(r, 1f / r)
}

/** Size of the video when best-fit inside the screen (letterboxed). */
internal fun fitSize(
    videoWidth: Int,
    videoHeight: Int,
    screenWidth: Int,
    screenHeight: Int
): Pair<Float, Float> {
    if (videoWidth <= 0 || videoHeight <= 0 || screenWidth <= 0 || screenHeight <= 0) {
        return 0f to 0f
    }
    val scale = minOf(
        screenWidth.toFloat() / videoWidth.toFloat(),
        screenHeight.toFloat() / videoHeight.toFloat()
    )
    return videoWidth * scale to videoHeight * scale
}
