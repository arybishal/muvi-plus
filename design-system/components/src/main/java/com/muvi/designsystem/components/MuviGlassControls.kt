package com.muvi.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
    // Exact LiquidGlassKit v3 GlassSwitch (FileSpace v0.3.0 verbatim).
    Box(modifier) {
        com.muvi.designsystem.backdrop.GlassSwitch(
            checked = checked,
            onCheckedChange = { if (enabled) onCheckedChange?.invoke(it) },
        )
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
    var dragIndex by remember { mutableStateOf(-1) }
    var dragPx by remember { mutableFloatStateOf(0f) }
    var dragStartX by remember { mutableFloatStateOf(0f) }
    var dragStartPillPx by remember { mutableFloatStateOf(0f) }
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (dark) Color(0xFF121212).copy(alpha = 0.55f)
                else Color(0xFF55478C).copy(alpha = 0.07f)
            )
            .border(
                1.dp,
                if (dark) Color.White.copy(alpha = 0.16f)
                else Color.White.copy(alpha = 0.7f),
                RoundedCornerShape(14.dp),
            )
            .padding(4.dp)
            .height(40.dp)
            .pointerInput(options) {
                val segPx = size.width.toFloat() / options.size.coerceAtLeast(1)
                detectTapGestures { offset ->
                    onSelect(((offset.x / segPx).toInt()).coerceIn(0, options.size - 1))
                }
            }
            .pointerInput(options) {
                val segPx = size.width.toFloat() / options.size.coerceAtLeast(1)
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        // Respect the grab point: pill follows the finger
                        // delta 1:1 from where it was, never snaps centre.
                        dragStartX = offset.x
                        dragStartPillPx = segPx * selectedIndex.coerceIn(0, options.size - 1)
                        dragPx = dragStartPillPx
                        dragIndex = selectedIndex.coerceIn(0, options.size - 1)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragPx = (dragStartPillPx + (change.position.x - dragStartX))
                            .coerceIn(0f, size.width - segPx)
                        val idx = (((dragPx + segPx / 2f) / segPx).toInt())
                            .coerceIn(0, options.size - 1)
                        if (idx != dragIndex) {
                            dragIndex = idx
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDragEnd = {
                        if (dragIndex >= 0) onSelect(dragIndex)
                        dragIndex = -1
                    },
                    onDragCancel = { dragIndex = -1 },
                )
            },
    ) {
        val count = options.size.coerceAtLeast(1)
        val segmentWidth = maxWidth / count
        val density = LocalDensity.current
        val settledOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex.coerceIn(0, count - 1),
            // Tap/release: critically damped, no bounce (bounce is only
            // for momentum gestures); interruptible from current value.
            animationSpec = if (reduced) tween(0)
            else spring(dampingRatio = 1f, stiffness = 420f),
            label = "glassSegmentPill",
        )
        // While the finger is down the pill IS the finger: direct offset,
        // no spring/transition trailing behind the drag.
        val pillOffset = if (dragIndex >= 0) with(density) { dragPx.toDp() } else settledOffset
        // Sliding selected glass pill.
        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .then(
                    Modifier.background(
                        Brush.verticalGradient(
                            listOf(
                                MuviColors.Accent.copy(alpha = if (dark) 0.42f else 0.30f),
                                MuviColors.Accent.copy(alpha = if (dark) 0.30f else 0.20f),
                            )
                        )
                    )
                )
                .border(
                    1.dp,
                    MuviColors.Accent.copy(alpha = 0.65f),
                    RoundedCornerShape(10.dp),
                )
        )
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, label ->
                val selected = index == if (dragIndex >= 0) dragIndex else selectedIndex
                val textColor by animateColorAsState(
                    targetValue = when {
                        selected && dark -> Color.White
                        selected -> Color(0xFF453A75)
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
            selected -> MuviColors.Accent.copy(alpha = 0.92f)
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
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .semantics { role = Role.Tab; contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (selected) "✓ $label" else label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = content,
            maxLines = 1,
            softWrap = false,
        )
    }
}
