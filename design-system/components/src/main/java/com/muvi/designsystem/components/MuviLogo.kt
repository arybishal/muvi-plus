package com.muvi.designsystem.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * MUVI Plus logo Pro 3 (user-picked 2026-12-29): purple-to-orange ribbon M
 * on a dark tile. Same exact artwork as the launcher adaptive icon.
 */
@Composable
fun MuviLogo(size: Dp = 48.dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.muvi_logo_pro3),
        contentDescription = "MUVI Plus logo",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.24f))
    )
}
