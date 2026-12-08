package com.muvi.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muvi.designsystem.backdrop.MuviBackdrop
import com.muvi.designsystem.backdrop.muviGlassSurface
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviRadius
import com.muvi.designsystem.theme.MuviSpacing

@Composable
fun MuviGlassCard(
    modifier: Modifier = Modifier,
    backdrop: MuviBackdrop? = null,
    corner: Dp = MuviRadius.md,
    tint: Color = MuviColors.Glass,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .muviGlassSurface(RoundedCornerShape(corner), backdrop = backdrop, tint = tint)
            .padding(MuviSpacing.md),
        content = content
    )
}

@Composable
fun MuviSectionTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MuviColors.TextPrimary)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextSecondary)
        }
    }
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
        modifier = modifier.fillMaxWidth().padding(MuviSpacing.lg).semantics { contentDescription = "$title. $message" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = MuviColors.Accent, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(MuviSpacing.md))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MuviColors.TextPrimary)
        Spacer(Modifier.height(MuviSpacing.sm))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextSecondary)
        if (action != null) {
            Spacer(Modifier.height(MuviSpacing.md))
            action()
        }
    }
}

@Composable
fun MuviInfoRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextSecondary)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MuviColors.TextPrimary)
    }
}
