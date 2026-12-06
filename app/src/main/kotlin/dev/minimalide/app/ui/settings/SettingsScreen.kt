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
import dev.minimalide.app.ui.design.components.Eyebrow
import dev.minimalide.app.ui.design.components.IdeExpressiveScaffold
import dev.minimalide.app.ui.design.components.SupportingOnContainer
import dev.minimalide.app.ui.design.theme.IdeShapes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onKeystoreClick: () -> Unit,
) {
    IdeExpressiveScaffold(
        title = "Settings",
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
                Eyebrow(text = "Build & Signing")
            }

            item {
                Card(
                    onClick = onKeystoreClick,
                    shape = IdeShapes.ProjectCard,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Signing Keystores", style = MaterialTheme.typography.titleMedium)
                        SupportingOnContainer(
                            text = "Manage debug and release APK signing keys.",
                            onContainer = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            item {
                Eyebrow(text = "About IDE")
            }

            item {
                Card(
                    shape = IdeShapes.ProjectCard,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Minimal Native Android IDE", style = MaterialTheme.typography.titleMedium)
                        SupportingOnContainer(
                            text = "Version 1.0.0 • On-Device Kotlin 2.4 & JDT Compiler",
                            onContainer = MaterialTheme.colorScheme.onSurface,
                        )
                        SupportingOnContainer(
                            text = "A clean, bloat-free IDE built natively for Android devices.",
                            onContainer = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}