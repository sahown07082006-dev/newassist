package dev.minimalide.app.ui.design.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.minimalide.app.ui.design.theme.IdeShapes

@Composable
fun EmptyStateCard(
    title: String,
    subtitle: String,
    icon: ImageVector = IdeIcons.Add,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    val cardModifier = modifier
        .fillMaxWidth()
        .dashedBorder(color = c.outlineVariant, cornerRadius = 22.dp)

    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, tint = c.primary, modifier = Modifier.size(28.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            SupportingOnContainer(text = subtitle, onContainer = c.onSurfaceVariant)
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = IdeShapes.ProjectCard,
            color = Color.Transparent,
            contentColor = c.onSurface,
            modifier = cardModifier,
            content = content,
        )
    } else {
        Surface(
            shape = IdeShapes.ProjectCard,
            color = Color.Transparent,
            contentColor = c.onSurface,
            modifier = cardModifier,
            content = content,
        )
    }
}