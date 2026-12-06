package dev.minimalide.app.ui.workspace.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.minimalide.app.ui.design.components.IdeIcons
import dev.minimalide.app.ui.design.theme.LocalSyntaxColors

@Composable
fun EditorTabsStrip(
    tabs: List<EditorTabState>,
    activeTabPath: String?,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tabs.isEmpty()) return

    val colors = MaterialTheme.colorScheme
    val syntax = LocalSyntaxColors.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceContainerLow),
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(tabs, key = { it.filePath }) { tab ->
                val active = tab.filePath == activeTabPath
                val container = if (active) colors.surface else colors.surfaceContainer
                val contentColor = if (active) colors.onSurface else colors.onSurfaceVariant
                val accent = when (tab.session.language) {
                    CodeLanguage.Kotlin -> syntax.type
                    CodeLanguage.Java -> syntax.keyword
                    CodeLanguage.Xml -> syntax.xmlTag
                    CodeLanguage.Json, CodeLanguage.Proguard -> syntax.annotation
                    else -> colors.onSurfaceVariant
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = container,
                    tonalElevation = if (active) 2.dp else 0.dp,
                    modifier = Modifier
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectTab(tab.filePath) },
                ) {
                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(start = 10.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = tab.fileName,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (tab.isDirty) {
                                Spacer(Modifier.width(5.dp))
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(colors.primary),
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable { onCloseTab(tab.filePath) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = IdeIcons.Close,
                                    contentDescription = "Close ${tab.fileName}",
                                    tint = contentColor.copy(alpha = 0.72f),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        if (active) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(2.5.dp)
                                    .background(colors.primary),
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.5f))
    }
}