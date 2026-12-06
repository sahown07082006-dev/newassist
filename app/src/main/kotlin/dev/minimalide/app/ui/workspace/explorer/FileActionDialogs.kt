package dev.minimalide.app.ui.workspace.explorer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.minimalide.app.ui.design.components.IdeConfirmDialog
import dev.minimalide.app.ui.design.components.IdeIcons
import dev.minimalide.app.ui.design.components.IdeTextInputDialog
import dev.minimalide.engine.project.FileNode

sealed interface FileDialogState {
    data class ActionMenu(val node: FileNode) : FileDialogState
    data class NewFile(val parentDirPath: String, val parentName: String) : FileDialogState
    data class NewFolder(val parentDirPath: String, val parentName: String) : FileDialogState
    data class Rename(val node: FileNode) : FileDialogState
    data class Delete(val node: FileNode) : FileDialogState
}

fun validateEntryName(raw: String): String? {
    val trimmed = raw.trim()
    return when {
        trimmed.isEmpty() -> "Name cannot be empty"
        trimmed == "." || trimmed == ".." -> "Invalid name"
        trimmed.contains('/') || trimmed.contains('\\') -> "Name cannot contain slashes"
        else -> null
    }
}

@Composable
fun FileActionDialogsHost(
    state: FileDialogState?,
    onDismiss: () -> Unit,
    onRequestDialog: (FileDialogState) -> Unit,
    onCreateFile: (parentDirPath: String, fileName: String) -> Unit,
    onCreateFolder: (parentDirPath: String, folderName: String) -> Unit,
    onRename: (node: FileNode, newName: String) -> Unit,
    onDelete: (node: FileNode) -> Unit,
) {
    when (state) {
        null -> Unit

        is FileDialogState.ActionMenu -> {
            val node = state.node
            AlertDialog(
                onDismissRequest = onDismiss,
                shape = MaterialTheme.shapes.extraLarge,
                title = {
                    Text(
                        text = node.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (node.isDirectory) {
                            DialogMenuItem(
                                icon = ExplorerIcons.NoteAdd,
                                label = "New File",
                                onClick = {
                                    onRequestDialog(FileDialogState.NewFile(node.path, node.name))
                                },
                            )
                            DialogMenuItem(
                                icon = ExplorerIcons.CreateNewFolder,
                                label = "New Folder",
                                onClick = {
                                    onRequestDialog(FileDialogState.NewFolder(node.path, node.name))
                                },
                            )
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        }
                        DialogMenuItem(
                            icon = IdeIcons.Code,
                            label = "Rename",
                            onClick = { onRequestDialog(FileDialogState.Rename(node)) },
                        )
                        DialogMenuItem(
                            icon = IdeIcons.Delete,
                            label = "Delete",
                            tint = MaterialTheme.colorScheme.error,
                            onClick = { onRequestDialog(FileDialogState.Delete(node)) },
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("Close") }
                },
            )
        }

        is FileDialogState.NewFile -> {
            IdeTextInputDialog(
                title = "New File in ${state.parentName}",
                label = "File name (e.g. MainActivity.kt)",
                initialValue = "",
                confirmLabel = "Create",
                validator = ::validateEntryName,
                onConfirm = { name ->
                    onCreateFile(state.parentDirPath, name)
                    onDismiss()
                },
                onDismiss = onDismiss,
            )
        }

        is FileDialogState.NewFolder -> {
            IdeTextInputDialog(
                title = "New Folder in ${state.parentName}",
                label = "Folder name",
                initialValue = "",
                confirmLabel = "Create",
                validator = ::validateEntryName,
                onConfirm = { name ->
                    onCreateFolder(state.parentDirPath, name)
                    onDismiss()
                },
                onDismiss = onDismiss,
            )
        }

        is FileDialogState.Rename -> {
            IdeTextInputDialog(
                title = "Rename ${if (state.node.isDirectory) "Folder" else "File"}",
                label = "New name",
                initialValue = state.node.name,
                confirmLabel = "Rename",
                validator = ::validateEntryName,
                onConfirm = { newName ->
                    if (newName != state.node.name) {
                        onRename(state.node, newName)
                    }
                    onDismiss()
                },
                onDismiss = onDismiss,
            )
        }

        is FileDialogState.Delete -> {
            val kind = if (state.node.isDirectory) "folder" else "file"
            IdeConfirmDialog(
                title = "Delete ${state.node.name}?",
                message = "This will permanently remove the $kind from disk.",
                confirmLabel = "Delete",
                isDestructive = true,
                onConfirm = {
                    onDelete(state.node)
                    onDismiss()
                },
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
private fun DialogMenuItem(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Surface(
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = tint,
            )
        }
    }
}