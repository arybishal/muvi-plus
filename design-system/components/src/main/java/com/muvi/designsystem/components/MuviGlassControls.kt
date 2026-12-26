package com.muvi.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muvi.designsystem.theme.LocalReducedEffects
import com.muvi.designsystem.theme.MuviColors

/**
 * iPhone-style Liquid Glass controls (tint glass only — these live inside
 * the recorded content layer, so real backdrop blur would self-record;
 * topology rule). Glass track, glass thumb with specular highlight and
 * border, spring slide + tint morph, press scale. Reduced effects =
 * instant, no spring.
 */
@Composable
fun MuviGlassSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val reduced = LocalReducedEffects.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = if (reduced) tween(0) else spring(dampingRatio = 0.62f, stiffness = 380f),
        label = "glassSwitchThumb",
    )
    val trackColor by animateColorAsState(
        targetValue = when {
            checked -> MuviColors.Accent.copy(alpha = 0.88f)
            dark -> Color.White.copy(alpha = 0.16f)
            else -> Color(0xFF55478C).copy(alpha = 0.16f)
        },
        animationSpec = tween(if (reduced) 0 else 220),
        label = "glassSwitchTrack",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "glassSwitchPress",
    )
    Box(
        modifier = modifier
            .scale(pressScale)
            .size(width = 52.dp, height = 32.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(
                1.dp,
                if (dark) Color.White.copy(alpha = 0.28f)
                else Color.White.copy(alpha = 0.65f),
                CircleShape,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled && onCheckedChange != null,
                role = Role.Switch,
            ) { onCheckedChange?.invoke(!checked) }
            .semantics { contentDescription = if (checked) "On" else "Off" },
    ) {
        // Specular sheen across the top of the track.
        Box(
            Modifier
                .fillMaxWidth()
                .height(14.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.30f), Color.Transparent)
                    )
                )
        )
        // Glass thumb.
        Box(
            modifier = Modifier
                .offset(x = thumbOffset, y = 2.dp)
                .size(28.dp)
                .shadow(3.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.98f),
                            Color.White.copy(alpha = 0.82f),
                        )
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.9f), CircleShape),
        ) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 3.dp)
                    .size(width = 14.dp, height = 7.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.95f))
            )
        }
    }
}

/**
 * Glass segmented toggle: translucent track, selected glass pill slides
 * with a spring to the tapped segment. Tint glass only (topology rule).
 */
@Composable
fun MuviGlassSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReducedEffects.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (dark) Color(0xFF1E1E21).copy(alpha = 0.82f)
                else Color(0xFFE8E4F4).copy(alpha = 0.9f)
            )
            .border(
                1.dp,
                if (dark) Color.White.copy(alpha = 0.16f)
                else Color.White.copy(alpha = 0.7f),
                RoundedCornerShape(14.dp),
            )
            .padding(4.dp)
            .height(38.dp),
    ) {
        val count = options.size.coerceAtLeast(1)
        val segmentWidth = maxWidth / count
        val pillOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex.coerceIn(0, count - 1),
            animationSpec = if (reduced) tween(0)
            else spring(dampingRatio = 0.68f, stiffness = 360f),
            label = "glassSegmentPill",
        )
        // Sliding selected glass pill.
        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .shadow(2.dp, RoundedCornerShape(10.dp), clip = false)
                .clip(RoundedCornerShape(10.dp))
                .then(
                    if (dark) Modifier.background(MuviColors.Accent.copy(alpha = 0.88f))
                    else Modifier.background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.98f),
                                Color.White.copy(alpha = 0.86f),
                            )
                        )
                    )
                )
                .border(
                    1.dp,
                    Color.White.copy(alpha = if (dark) 0.35f else 0.9f),
                    RoundedCornerShape(10.dp),
                )
        )
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = when {
                        selected && dark -> Color(0xFF1A0E00)
                        selected -> Color(0xFF55478C)
                        else -> MuviColors.TextSecondary
                    },
                    animationSpec = tween(if (reduced) 0 else 180),
                    label = "glassSegmentText",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(index) }
                        .semantics { role = Role.Tab; contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Glass selection chip: tint morph + press scale, spring unless reduced. */
@Composable
fun MuviGlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReducedEffects.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val container by animateColorAsState(
        targetValue = when {
            selected -> MuviColors.Accent.copy(alpha = 0.88f)
            dark -> Color.White.copy(alpha = 0.10f)
            else -> Color(0xFF55478C).copy(alpha = 0.08f)
        },
        animationSpec = tween(if (reduced) 0 else 200),
        label = "glassChipContainer",
    )
    val content by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
        else MuviColors.TextSecondary,
        animationSpec = tween(if (reduced) 0 else 200),
        label = "glassChipContent",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "glassChipPress",
    )
    Box(
        modifier = modifier
            .scale(pressScale)
            .clip(CircleShape)
            .background(container)
            .border(
                1.dp,
                if (selected) Color.White.copy(alpha = 0.45f)
                else if (dark) Color.White.copy(alpha = 0.20f)
                else Color.White.copy(alpha = 0.65f),
                CircleShape,
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { role = Role.Tab; contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = content,
            maxLines = 1,
        )
    }
}
