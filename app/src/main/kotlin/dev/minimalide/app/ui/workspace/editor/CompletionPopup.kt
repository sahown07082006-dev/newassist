package dev.minimalide.app.ui.workspace.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.minimalide.app.ui.design.theme.IdeCodeFontFamily
import dev.minimalide.app.ui.design.theme.LocalSyntaxColors

enum class CompletionKind(val badge: String) {
    CLASS("C"),
    FUNCTION("F"),
    PROPERTY("P"),
    KEYWORD("K"),
    TAG("T"),
    OTHER("•"),
}

@Immutable
data class CompletionItem(
    val label: String,
    val detail: String = "",
    val kind: CompletionKind = CompletionKind.OTHER,
    val insertText: String = label,
)

@Composable
fun CompletionPopup(
    items: List<CompletionItem>,
    selectedIndex: Int,
    onSelect: (CompletionItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    val colors = MaterialTheme.colorScheme
    val syntax = LocalSyntaxColors.current
    val shape = RoundedCornerShape(14.dp)

    Surface(
        shape = shape,
        color = colors.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .widthIn(min = 220.dp, max = 340.dp)
            .heightIn(max = 220.dp)
            .border(1.dp, colors.outlineVariant, shape),
    ) {
        LazyColumn(modifier = Modifier.padding(vertical = 4.dp)) {
            itemsIndexed(items) { index, item ->
                val selected = index == selectedIndex
                val badgeTint = when (item.kind) {
                    CompletionKind.CLASS -> syntax.type
                    CompletionKind.FUNCTION -> syntax.functionCall
                    CompletionKind.PROPERTY -> syntax.xmlAttribute
                    CompletionKind.KEYWORD -> syntax.keyword
                    CompletionKind.TAG -> syntax.xmlTag
                    CompletionKind.OTHER -> colors.onSurfaceVariant
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) colors.primaryContainer.copy(alpha = 0.65f)
                            else androidx.compose.ui.graphics.Color.Transparent,
                        )
                        .clickable { onSelect(item) }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(badgeTint.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = item.kind.badge,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = IdeCodeFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                            ),
                            color = badgeTint,
                        )
                    }
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = IdeCodeFontFamily,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (item.detail.isNotBlank()) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = item.detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}