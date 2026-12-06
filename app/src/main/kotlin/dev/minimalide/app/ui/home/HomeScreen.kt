package dev.minimalide.app.ui.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.minimalide.app.ui.design.components.EmptyStateCard
import dev.minimalide.app.ui.design.components.ExpressiveProjectCard
import dev.minimalide.app.ui.design.components.Eyebrow
import dev.minimalide.app.ui.design.components.IdeExpressiveScaffold
import dev.minimalide.app.ui.design.components.IdeIcons
import dev.minimalide.app.ui.design.components.PrimaryActionButton
import dev.minimalide.app.ui.design.components.SquareToneButton
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onCreateProjectClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onOpenWorkspace: (String) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val openDocumentTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri != null) {
            // Note: SAF Uri resolves via StorageAccess/PathUtils
            val file = File(uri.path ?: "")
            if (file.exists() && file.isDirectory) {
                viewModel.openDirectory(file, onOpenWorkspace)
            }
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
        }
    }

    IdeExpressiveScaffold(
        title = "Projects",
        largeHeader = true,
        actions = {
            IconButton(onClick = onSettingsClick) {
                Icon(IdeIcons.Settings, contentDescription = "Settings")
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PrimaryActionButton(
                        label = "New Android Project",
                        icon = IdeIcons.Add,
                        onClick = onCreateProjectClick,
                        modifier = Modifier.weight(1f),
                    )
                    SquareToneButton(
                        icon = IdeIcons.FolderOpen,
                        contentDescription = "Open project folder",
                        onClick = { openDocumentTreeLauncher.launch(null) },
                    )
                }
            }

            item {
                Spacer(Modifier.height(8.dp))
                Eyebrow(text = "Recent Projects")
            }

            if (uiState.recentProjects.isEmpty() && !uiState.isLoading) {
                item {
                    EmptyStateCard(
                        title = "No projects yet",
                        subtitle = "Create a new Android project or open an existing directory to start coding.",
                        icon = IdeIcons.Android,
                        onClick = onCreateProjectClick,
                    )
                }
            } else {
                items(uiState.recentProjects, key = { it.rootPath }) { project ->
                    ExpressiveProjectCard(
                        name = project.name,
                        packageName = project.packageName,
                        languageTag = project.language.tag,
                        lastOpenedText = viewModel.formatLastOpened(project.lastOpenedMillis),
                        onOpen = { onOpenWorkspace(project.rootPath) },
                        onDelete = { viewModel.removeProject(project.rootPath) },
                    )
                }
            }
        }
    }
}