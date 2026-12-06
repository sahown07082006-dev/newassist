package dev.minimalide.app.ui.workspace.explorer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.minimalide.app.ui.design.components.Eyebrow
import dev.minimalide.app.ui.design.components.PillChip
import dev.minimalide.engine.project.FileNode

@Composable
fun FileExplorerDrawerSheet(
    projectName: String,
    packageName: String,
    rootNode: FileNode?,
    expandedPaths: Set<String>,
    activeFilePath: String?,
    dirtyFilePaths: Set<String>,
    showBuildDir: Boolean,
    onToggleShowBuildDir: () -> Unit,
    onToggleExpand: (FileNode) -> Unit,
    onOpenFile: (FileNode) -> Unit,
    onShowActions: (FileNode) -> Unit,
    onNewFileInRoot: () -> Unit,
    onNewFolderInRoot: () -> Unit,
    onRefreshTree: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember(rootNode, expandedPaths) {
        flattenFileTree(rootNode, expandedPaths, includeRoot = false)
    }

    ModalDrawerSheet(
        modifier = modifier.width(304.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxHeight()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 10.dp),
            ) {
                Eyebrow(text = "Project Explorer")
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = projectName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (packageName.isNotBlank()) {
                            Text(
                                text = packageName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    IconButton(onClick = onNewFileInRoot, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = ExplorerIcons.NoteAdd,
                            contentDescription = "New File",
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onNewFolderInRoot, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = ExplorerIcons.CreateNewFolder,
                            contentDescription = "New Folder",
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onRefreshTree, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = ExplorerIcons.Refresh,
                            contentDescription = "Refresh",
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillChip(
                        label = if (showBuildDir) "Showing build/" else "Show build/",
                        selected = showBuildDir,
                        onClick = onToggleShowBuildDir,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            if (rows.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No files in project",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 6.dp),
                ) {
                    items(rows, key = { it.node.path }) { row ->
                        val node = row.node
                        FileTreeRowItem(
                            row = row,
                            isSelected = !node.isDirectory && node.path == activeFilePath,
                            isDirty = !node.isDirectory && node.path in dirtyFilePaths,
                            onClick = {
                                if (node.isDirectory) onToggleExpand(node) else onOpenFile(node)
                            },
                            onLongClick = { onShowActions(node) },
                            onMoreClick = { onShowActions(node) },
                        )
                    }
                }
            }
        }
    }
}