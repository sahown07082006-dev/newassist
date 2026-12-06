package dev.minimalide.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.minimalide.app.MinimalIdeApplication
import dev.minimalide.app.ui.design.components.Eyebrow
import dev.minimalide.app.ui.design.components.IdeExpressiveScaffold
import dev.minimalide.app.ui.design.components.MonoChip
import dev.minimalide.app.ui.design.components.SupportingOnContainer
import dev.minimalide.app.ui.design.theme.IdeShapes
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeystoreScreen(
    onNavigateBack: () -> Unit,
) {
    val app = MinimalIdeApplication.instance
    val debugKeystore = File(app.appHomeDir, "debug.keystore")

    IdeExpressiveScaffold(
        title = "Keystore Manager",
        onNavigateBack = onNavigateBack,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Eyebrow(text = "Default Debug Key")
            }

            item {
                Card(
                    shape = IdeShapes.ProjectCard,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Android Debug Key", style = MaterialTheme.typography.titleMedium)
                        MonoChip(text = "Alias: androiddebugkey")
                        MonoChip(text = "Status: ${if (debugKeystore.exists()) "Provisioned" else "Missing"}")
                        SupportingOnContainer(
                            text = "Used automatically to sign debug builds for local testing.",
                            onContainer = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            item {
                Eyebrow(text = "Release Key Generation")
            }

            item {
                Card(
                    shape = IdeShapes.ProjectCard,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Custom Release Keystore", style = MaterialTheme.typography.titleMedium)
                        SupportingOnContainer(
                            text = "Generates PKCS12 self-signed release keys in-process via BouncyCastle.",
                            onContainer = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}