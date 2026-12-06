package dev.minimalide.app.ui.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.minimalide.app.ui.design.theme.IdeShapes

fun Color.darken(factor: Float): Color =
    Color(red * factor, green * factor, blue * factor, alpha)

@Composable
fun ProjectTile(
    initial: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    Box(
        modifier = modifier
            .size(size)
            .background(
                brush = Brush.linearGradient(listOf(accentColor, accentColor.darken(0.55f))),
                shape = IdeShapes.Tile,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial.take(1).uppercase(),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.42f).sp,
        )
    }
}

@Composable
fun ExpressiveProjectCard(
    name: String,
    packageName: String,
    languageTag: String,
    lastOpenedText: String,
    onOpen: () -> Unit,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    tileColor: Color = MaterialTheme.colorScheme.primary,
) {
    val c = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onOpen,
        shape = IdeShapes.ProjectCard,
        color = c.surfaceContainerLow,
        contentColor = c.onSurface,
        interactionSource = interaction,
        modifier = modifier.fillMaxWidth().pressScale(interaction),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ProjectTile(initial = name, accentColor = tileColor)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MonoChip(text = packageName, modifier = Modifier.weight(1f, fill = false))
                    MonoChip(
                        text = languageTag,
                        container = c.secondaryContainer,
                        content = c.onSecondaryContainer,
                    )
                }
                SupportingOnContainer(text = lastOpenedText, onContainer = c.onSurface)
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = IdeIcons.Delete,
                        contentDescription = "Remove project",
                        tint = c.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun TemplateCard(
    title: String,
    description: String,
    tag: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    val container = if (selected) c.primaryContainer else c.surfaceContainer
    val onContainer = if (selected) c.onPrimaryContainer else c.onSurface
    val interaction = remember { MutableInteractionSource() }

    Surface(
        onClick = onClick,
        shape = IdeShapes.ProjectCard,
        color = container,
        contentColor = onContainer,
        interactionSource = interaction,
        modifier = modifier.fillMaxWidth().clip(IdeShapes.ProjectCard).pressScale(interaction),
    ) {
        Box(Modifier.fillMaxWidth()) {
            WatermarkIcon(
                icon = icon,
                onContainer = onContainer,
                size = 88.dp,
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = 14.dp, y = 14.dp),
            )
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
                    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    MonoChip(
                        text = tag,
                        container = if (selected) c.onPrimaryContainer else c.surfaceContainerHigh,
                        content = if (selected) c.primaryContainer else c.onSurfaceVariant,
                    )
                }
                SupportingOnContainer(text = description, onContainer = onContainer)
            }
        }
    }
}

@Composable
fun BuildStatusCard(
    title: String,
    detail: String,
    isError: Boolean,
    isSuccess: Boolean,
    onInstallApk: (() -> Unit)? = null,
    onSaveApk: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    val container = when {
        isError -> c.errorContainer
        isSuccess -> c.primaryContainer
        else -> c.surfaceContainerHigh
    }
    val onContainer = when {
        isError -> c.onErrorContainer
        isSuccess -> c.onPrimaryContainer
        else -> c.onSurface
    }
    Surface(
        shape = IdeShapes.ProjectCard,
        color = container,
        contentColor = onContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            SupportingOnContainer(text = detail, onContainer = onContainer)
            if (isSuccess && (onInstallApk != null || onSaveApk != null)) {
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (onInstallApk != null) {
                        FilledTonalButton(onClick = onInstallApk, shape = RoundedCornerShape(14.dp)) {
                            Icon(IdeIcons.Android, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Install APK")
                        }
                    }
                    if (onSaveApk != null) {
                        FilledTonalButton(onClick = onSaveApk, shape = RoundedCornerShape(14.dp)) {
                            Icon(IdeIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Save APK")
                        }
                    }
                }
            }
        }
    }
}