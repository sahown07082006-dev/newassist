package dev.minimalide.app.ui.workspace.build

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
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.minimalide.app.ui.design.components.Eyebrow
import dev.minimalide.app.ui.design.components.IdeIcons
import dev.minimalide.app.ui.design.components.MonoChip
import dev.minimalide.app.ui.design.components.SupportingOnContainer
import java.io.File

@Composable
fun ApkActionDialog(
    apkFile: File,
    onInstall: () -> Unit,
    onSaveToDownloads: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sizeKb = (apkFile.length() / 1024L)
    val sizeText = if (sizeKb > 1024L) String.format("%.2f MB", sizeKb / 1024f) else "$sizeKb KB"

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = {
            Text(
                text = "APK Generated",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = apkFile.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MonoChip(text = sizeText)
                    MonoChip(text = "Signed & Ready")
                }
                SupportingOnContainer(
                    text = "The application package is signed and ready for installation or distribution.",
                    onContainer = MaterialTheme.colorScheme.onSurface,
                )

                Spacer(Modifier.height(6.dp))
                Eyebrow(text = "Available Actions")

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onInstall,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(IdeIcons.Android, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Install on this Device")
                    }

                    FilledTonalButton(
                        onClick = onSaveToDownloads,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(IdeIcons.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Save to Downloads Folder")
                    }

                    OutlinedButton(
                        onClick = onShare,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(IdeIcons.Code, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Share APK File")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}