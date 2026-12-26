package com.muvi.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviRadius
import com.muvi.designsystem.theme.MuviSpacing

@Composable
fun MuviStatChip(label: String, modifier: Modifier = Modifier, tint: Color = MuviColors.SurfaceElevated) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(MuviRadius.pill),
        color = tint,
        border = BorderStroke(1.dp, MuviColors.BorderSubtle)
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MuviColors.TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
fun MuviFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Glass chip: translucent control layer, accent only when selected.
    // LiquidGlassKit: ChipAlpha tint, selected accent at 0.88.
    val bg = if (selected) MuviColors.Accent.copy(alpha = 0.88f) else MuviColors.SurfaceElevated.copy(alpha = 0.58f)
    val border = if (selected) MuviColors.Accent else MuviColors.BorderSubtle
    val textColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MuviColors.TextSecondary
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(MuviRadius.pill))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(MuviRadius.pill),
        color = bg,
        shadowElevation = if (selected) 2.dp else 0.dp,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
            maxLines = 1
        )
    }
}

@Composable
fun MuviBadge(
    text: String,
    color: Color = MuviColors.Accent,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(MuviRadius.pill),
        color = color.copy(alpha = 0.14f)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1
        )
    }
}

@Composable
fun MuviGradientIconBadge(
    icon: ImageVector,
    gradient: Brush,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 44.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(MuviRadius.sm))
            .background(gradient),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun MuviCirclePlayButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MuviColors.SurfaceElevated,
        modifier = modifier.size(34.dp).clip(CircleShape).clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.PlayArrow, contentDescription = "Play", tint = MuviColors.Accent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun MuviSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = MuviColors.TextMuted, style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "Search", tint = MuviColors.TextSecondary) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Outlined.Close, contentDescription = "Clear search", tint = MuviColors.TextSecondary)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(MuviRadius.pill),
        textStyle = MaterialTheme.typography.bodyMedium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = MuviColors.TextPrimary,
            unfocusedTextColor = MuviColors.TextPrimary,
            focusedBorderColor = MuviColors.Accent,
            unfocusedBorderColor = MuviColors.Border,
            cursorColor = MuviColors.Accent,
            focusedContainerColor = MuviColors.Surface,
            unfocusedContainerColor = MuviColors.Surface,
        )
    )
}

@Composable
fun MuviListRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(MuviRadius.sm),
            color = MuviColors.AccentContainer,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = MuviColors.Accent, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(MuviSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MuviColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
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
        if (trailing != null) {
            Spacer(Modifier.width(MuviSpacing.sm))
            trailing()
        }
    }
}

@Composable
fun MuviSectionHeader(title: String, action: String? = null, onActionClick: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(top = MuviSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MuviColors.TextPrimary)
        if (action != null) {
            Text(
                text = action,
                style = MaterialTheme.typography.labelLarge,
                color = MuviColors.Accent,
                modifier = if (onActionClick != null) Modifier.clickable(onClick = onActionClick).padding(vertical = 2.dp) else Modifier
            )
        }
    }
}

@Composable
fun MuviSettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = MuviSpacing.md, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = MuviSpacing.md)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MuviColors.TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MuviColors.TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MuviColors.Accent,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = MuviColors.Border,
                uncheckedBorderColor = MuviColors.Border
            )
        )
    }
}

@Composable
fun MuviDivider() {
    HorizontalDivider(color = MuviColors.BorderSubtle, thickness = 1.dp)
}

@Composable
fun MuviSegmentedTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MuviRadius.pill))
            .background(MuviColors.Glass)
            .border(1.dp, MuviColors.GlassBorder, RoundedCornerShape(MuviRadius.pill))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tabs.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(MuviRadius.pill))
                    .background(if (selected) MuviColors.Accent else Color.Transparent)
                    .clickable { onSelect(index) }
                    .padding(vertical = 9.dp, horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MuviColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun MuviGradientProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    gradient: Brush = MuviColors.HeroGradient,
    trackColor: Color = MuviColors.SurfaceElevated,
    height: Dp = 6.dp
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(MuviRadius.pill))
            .background(trackColor)
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .height(height)
                    .clip(RoundedCornerShape(MuviRadius.pill))
                    .background(gradient)
            )
        }
    }
}
