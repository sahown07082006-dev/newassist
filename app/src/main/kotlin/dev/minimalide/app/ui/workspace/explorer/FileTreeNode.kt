package dev.minimalide.app.ui.workspace.explorer

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.minimalide.app.ui.design.components.IdeIcons
import dev.minimalide.app.ui.design.theme.IdeCodeFontFamily
import dev.minimalide.app.ui.design.theme.LocalSyntaxColors
import dev.minimalide.engine.project.FileNode

data class FlatTreeRow(
    val node: FileNode,
    val depth: Int,
    val isExpanded: Boolean,
)

fun flattenFileTree(
    root: FileNode?,
    expandedPaths: Set<String>,
    includeRoot: Boolean = false,
): List<FlatTreeRow> {
    if (root == null) return emptyList()
    val result = ArrayList<FlatTreeRow>(64)

    fun walk(node: FileNode, depth: Int) {
        val expanded = node.path in expandedPaths
        result.add(FlatTreeRow(node = node, depth = depth, isExpanded = expanded))
        if (node.isDirectory && expanded) {
            for (child in node.children) {
                walk(child, depth + 1)
            }
        }
    }

    if (includeRoot) {
        walk(root, 0)
    } else {
        for (child in root.children) {
            walk(child, 0)
        }
    }
    return result
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileTreeRowItem(
    row: FlatTreeRow,
    isSelected: Boolean,
    isDirty: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val syntax = LocalSyntaxColors.current
    val node = row.node
    val containerColor = if (isSelected) colors.secondaryContainer else Color.Transparent
    val textColor = if (isSelected) colors.onSecondaryContainer else colors.onSurface

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .height(38.dp)
            .padding(start = (8 + row.depth * 14).dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (node.isDirectory) {
            Icon(
                imageVector = if (row.isExpanded) ExplorerIcons.ChevronDown else ExplorerIcons.ChevronRight,
                contentDescription = if (row.isExpanded) "Collapse" else "Expand",
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = IdeIcons.FolderOpen,
                contentDescription = null,
                tint = if (isSelected) colors.primary else colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Spacer(Modifier.width(22.dp))
            FileExtensionBadge(
                fileName = node.name,
                keywordTint = syntax.keyword,
                typeTint = syntax.type,
                xmlTint = syntax.xmlTag,
                stringTint = syntax.stringLiteral,
                annotationTint = syntax.annotation,
            )
        }

        Spacer(Modifier.width(8.dp))

        Text(
            text = node.name,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isSelected || node.isDirectory) FontWeight.Medium else FontWeight.Normal,
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        if (isDirty) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(colors.primary),
            )
        }

        IconButton(
            onClick = onMoreClick,
            modifier = Modifier.size(28.dp),
        ) {
            Icon(
                imageVector = ExplorerIcons.MoreVert,
                contentDescription = "File options",
                tint = colors.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun FileExtensionBadge(
    fileName: String,
    keywordTint: Color,
    typeTint: Color,
    xmlTint: Color,
    stringTint: Color,
    annotationTint: Color,
) {
    val lower = fileName.lowercase()
    val (label, tint) = when {
        lower.endsWith(".kts") -> "KTS" to annotationTint
        lower.endsWith(".kt") -> "KT" to typeTint
        lower.endsWith(".java") -> "J" to keywordTint
        lower.endsWith(".xml") -> "XML" to xmlTint
        lower.endsWith(".gradle") -> "GR" to stringTint
        lower.endsWith(".pro") -> "PRO" to annotationTint
        lower.endsWith(".json") -> "{}" to stringTint
        lower.endsWith(".md") -> "MD" to typeTint
        else -> "TXT" to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = Modifier
            .size(width = 24.dp, height = 18.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = IdeCodeFontFamily,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = tint,
            maxLines = 1,
        )
    }
}

internal object ExplorerIcons {
    val ChevronRight: ImageVector by lazy {
        vector("ChevronRight") {
            moveTo(10f, 6f); lineTo(8.59f, 7.41f); lineTo(13.17f, 12f)
            lineTo(8.59f, 16.59f); lineTo(10f, 18f); lineTo(16f, 12f); close()
        }
    }

    val ChevronDown: ImageVector by lazy {
        vector("ChevronDown") {
            moveTo(16.59f, 8.59f); lineTo(12f, 13.17f); lineTo(7.41f, 8.59f)
            lineTo(6f, 10f); lineTo(12f, 16f); lineTo(18f, 10f); close()
        }
    }

    val MoreVert: ImageVector by lazy {
        vector("MoreVert") {
            moveTo(12f, 8f); curveTo(13.1f, 8f, 14f, 7.1f, 14f, 6f)
            curveTo(14f, 4.9f, 13.1f, 4f, 12f, 4f)
            curveTo(10.9f, 4f, 10f, 4.9f, 10f, 6f)
            curveTo(10f, 7.1f, 10.9f, 8f, 12f, 8f); close()
            moveTo(12f, 10f); curveTo(10.9f, 10f, 10f, 10.9f, 10f, 12f)
            curveTo(10f, 13.1f, 10.9f, 14f, 12f, 14f)
            curveTo(13.1f, 14f, 14f, 13.1f, 14f, 12f)
            curveTo(14f, 10.9f, 13.1f, 10f, 12f, 10f); close()
            moveTo(12f, 16f); curveTo(10.9f, 16f, 10f, 16.9f, 10f, 18f)
            curveTo(10f, 19.1f, 10.9f, 20f, 12f, 20f)
            curveTo(13.1f, 20f, 14f, 19.1f, 14f, 18f)
            curveTo(14f, 16.9f, 13.1f, 16f, 12f, 16f); close()
        }
    }

    val CreateNewFolder: ImageVector by lazy {
        vector("CreateNewFolder") {
            moveTo(20f, 6f); lineTo(12f, 6f); lineTo(10f, 4f); lineTo(4f, 4f)
            curveTo(2.89f, 4f, 2.01f, 4.89f, 2.01f, 6f); lineTo(2f, 18f)
            curveTo(2f, 19.11f, 2.89f, 20f, 4f, 20f); lineTo(20f, 20f)
            curveTo(21.11f, 20f, 22f, 19.11f, 22f, 18f); lineTo(22f, 8f)
            curveTo(22f, 6.89f, 21.11f, 6f, 20f, 6f); close()
            moveTo(19f, 14f); lineTo(16f, 14f); lineTo(16f, 17f); lineTo(14f, 17f)
            lineTo(14f, 14f); lineTo(11f, 14f); lineTo(11f, 12f); lineTo(14f, 12f)
            lineTo(14f, 9f); lineTo(16f, 9f); lineTo(16f, 12f); lineTo(19f, 12f); close()
        }
    }

    val NoteAdd: ImageVector by lazy {
        vector("NoteAdd") {
            moveTo(14f, 2f); lineTo(6f, 2f); curveTo(4.9f, 2f, 4.01f, 2.9f, 4.01f, 4f)
            lineTo(4f, 20f); curveTo(4f, 21.1f, 4.89f, 22f, 5.99f, 22f); lineTo(18f, 22f)
            curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f); lineTo(20f, 8f); close()
            moveTo(16f, 16f); lineTo(13f, 16f); lineTo(13f, 19f); lineTo(11f, 19f)
            lineTo(11f, 16f); lineTo(8f, 16f); lineTo(8f, 14f); lineTo(11f, 14f)
            lineTo(11f, 11f); lineTo(13f, 11f); lineTo(13f, 14f); lineTo(16f, 14f); close()
            moveTo(13f, 9f); lineTo(13f, 3.5f); lineTo(18.5f, 9f); close()
        }
    }

    val Refresh: ImageVector by lazy {
        vector("Refresh") {
            moveTo(17.65f, 6.35f)
            curveTo(16.2f, 4.9f, 14.21f, 4f, 12f, 4f)
            curveTo(7.58f, 4f, 4.01f, 7.58f, 4.01f, 12f)
            curveTo(4.01f, 16.42f, 7.58f, 20f, 12f, 20f)
            curveTo(15.73f, 20f, 18.84f, 17.45f, 19.73f, 14f); lineTo(17.65f, 14f)
            curveTo(16.83f, 16.33f, 14.61f, 18f, 12f, 18f)
            curveTo(8.69f, 18f, 6f, 15.31f, 6f, 12f)
            curveTo(6f, 8.69f, 8.69f, 6f, 12f, 6f)
            curveTo(13.66f, 6f, 15.14f, 6.69f, 16.22f, 7.78f); lineTo(13f, 11f)
            lineTo(20f, 11f); lineTo(20f, 4f); close()
        }
    }

    private fun vector(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(fill = SolidColor(Color.Black), pathBuilder = block).build()
}