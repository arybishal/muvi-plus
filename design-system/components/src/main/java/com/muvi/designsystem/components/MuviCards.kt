package com.muvi.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.muvi.designsystem.theme.LocalReducedEffects
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muvi.designsystem.backdrop.GlassTokens
import com.muvi.designsystem.backdrop.MuviBackdrop
import com.muvi.designsystem.backdrop.glassTint
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviRadius
import com.muvi.designsystem.theme.MuviSpacing

/**
 * Clean solid surface container for media content, settings groups, and status panels.
 */
@Composable
fun MuviSurfaceCard(
    modifier: Modifier = Modifier,
    corner: Dp = MuviRadius.md,
    containerColor: Color = MuviColors.Glass,
    borderColor: Color = MuviColors.BorderSubtle,
    padding: Dp = MuviSpacing.md,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(corner)
    Column(
        // TechKura exact in-content glass: glassTint CardAlpha + rim.
        modifier = modifier
            .glassTint(shape, GlassTokens.CardAlpha)
            .padding(padding),
        content = content
    )
}

@Composable
fun MuviGlassCard(
    modifier: Modifier = Modifier,
    backdrop: MuviBackdrop? = null,
    corner: Dp = MuviRadius.md,
    tint: Color = MuviColors.Surface,
    content: @Composable ColumnScope.() -> Unit
) {
    MuviSurfaceCard(
        modifier = modifier,
        corner = corner,
        containerColor = tint,
        borderColor = MuviColors.BorderSubtle,
        content = content
    )
}

@Composable
fun MuviTopBar(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = MuviSpacing.md, bottom = MuviSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                // Music-section header scale: one large focal title per screen.
                style = MaterialTheme.typography.headlineLarge,
                color = MuviColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuviColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

@Composable
fun MuviSectionTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    MuviTopBar(title = title, subtitle = subtitle, modifier = modifier)
}

@Composable
fun MuviEmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = MuviSpacing.md, vertical = MuviSpacing.lg)
            .semantics { contentDescription = "$title. $message" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(MuviRadius.md),
            color = MuviColors.SurfaceElevated,
            border = BorderStroke(1.dp, MuviColors.BorderSubtle),
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = MuviColors.Accent, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.height(MuviSpacing.md))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MuviColors.TextPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(MuviSpacing.xs))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextSecondary, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(MuviSpacing.md))
            action()
        }
    }
}

@Composable
fun MuviPermissionBanner(
    icon: ImageVector,
    title: String,
    message: String,
    buttonLabel: String,
    onGrantClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    MuviSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = MuviColors.Surface,
        borderColor = MuviColors.Border
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MuviSpacing.md)) {
            Surface(
                shape = RoundedCornerShape(MuviRadius.sm),
                color = MuviColors.AccentContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MuviColors.Accent, modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MuviColors.TextPrimary)
                Spacer(Modifier.height(2.dp))
                Text(message, style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextSecondary)
            }
        }
        Spacer(Modifier.height(MuviSpacing.md))
        MuviPrimaryButton(onClick = onGrantClick, modifier = Modifier.fillMaxWidth()) {
            Text(buttonLabel)
        }
    }
}

@Composable
fun MuviInfoRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextSecondary)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextPrimary)
    }
}

@Composable
fun MuviBrandHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Filled.Download,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = MuviSpacing.xs, bottom = MuviSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MuviColors.HeroGradient),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MuviColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MuviColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        trailing()
    }
}

@Composable
fun MuviStatusBanner(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Filled.CheckCircle,
    containerColor: Color = MuviColors.SuccessContainer,
    contentColor: Color = MuviColors.Success,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(MuviRadius.pill),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Press feedback 0.97, critically damped (emil/apple); share the card's interaction source. */
@Composable
fun Modifier.muviPressScale(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalReducedEffects.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
        label = "cardPress",
    )
    return this.scale(scale)
}
