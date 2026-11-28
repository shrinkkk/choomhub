package com.choomhub.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.choomhub.app.core.designsystem.theme.ChoomHubTheme

/** A tab in a row of tabs: tinted pink and outlined when [selected], quiet otherwise. */
@Composable
fun TabBox(selected: Boolean, modifier: Modifier, onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val colors = ChoomHubTheme.colors
    Box(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) colors.pink.copy(alpha = 0.14f) else colors.surface)
            .border(1.dp, if (selected) colors.pink.copy(alpha = 0.6f) else colors.lavender.copy(alpha = 0.15f), MaterialTheme.shapes.medium)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = ChoomHubTheme.spacing.sm),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
