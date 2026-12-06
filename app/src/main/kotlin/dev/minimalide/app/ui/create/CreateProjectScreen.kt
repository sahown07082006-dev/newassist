package dev.minimalide.app.ui.create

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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.minimalide.app.ui.design.components.Eyebrow
import dev.minimalide.app.ui.design.components.IdeExpressiveScaffold
import dev.minimalide.app.ui.design.components.IdeIcons
import dev.minimalide.app.ui.design.components.PillChip
import dev.minimalide.app.ui.design.components.TemplateCard
import dev.minimalide.app.ui.design.theme.IdeShapes
import dev.minimalide.engine.model.SourceLanguage
import dev.minimalide.engine.model.TemplateKind

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateProjectScreen(
    viewModel: CreateProjectViewModel,
    onNavigateBack: () -> Unit,
    onProjectCreated: (String) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
        }
    }

    IdeExpressiveScaffold(
        title = "New Project",
        onNavigateBack = onNavigateBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Button(
                    onClick = { viewModel.createProject(onProjectCreated) },
                    enabled = !uiState.isCreating,
                    shape = IdeShapes.PrimaryAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                ) {
                    if (uiState.isCreating) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Text("Create Android App", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Eyebrow(text = "Choose Starter Template")
            }

            items(TemplateKind.entries) { template ->
                TemplateCard(
                    title = template.title,
                    description = template.description,
                    tag = template.tag,
                    icon = when (template) {
                        TemplateKind.BASIC_APP -> IdeIcons.Android
                        TemplateKind.MATERIAL_YOU -> IdeIcons.Code
                        TemplateKind.JETPACK_COMPOSE -> IdeIcons.Terminal
                    },
                    selected = uiState.selectedTemplate == template,
                    onClick = { viewModel.onTemplateSelected(template) },
                )
            }

            item {
                Spacer(Modifier.height(8.dp))
                Eyebrow(text = "App Configuration")
            }

            item {
                OutlinedTextField(
                    value = uiState.appName,
                    onValueChange = viewModel::onAppNameChanged,
                    label = { Text("Application Name") },
                    singleLine = true,
                    shape = IdeShapes.ProjectCard,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                OutlinedTextField(
                    value = uiState.packageName,
                    onValueChange = viewModel::onPackageNameChanged,
                    label = { Text("Package Name") },
                    singleLine = true,
                    shape = IdeShapes.ProjectCard,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                Eyebrow(text = "Language")
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillChip(
                        label = "Kotlin",
                        selected = uiState.selectedLanguage == SourceLanguage.KOTLIN,
                        onClick = { viewModel.onLanguageSelected(SourceLanguage.KOTLIN) },
                    )
                    PillChip(
                        label = "Java",
                        selected = uiState.selectedLanguage == SourceLanguage.JAVA,
                        onClick = { viewModel.onLanguageSelected(SourceLanguage.JAVA) },
                    )
                }
            }

            item {
                Eyebrow(text = "Minimum SDK")
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(21, 24, 26, 30, 33).forEach { sdk ->
                        val isSupported = sdk >= uiState.selectedTemplate.minSdkFloor
                        if (isSupported) {
                            PillChip(
                                label = "API $sdk",
                                selected = uiState.minSdk == sdk,
                                onClick = { viewModel.onMinSdkSelected(sdk) },
                            )
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(60.dp)) // bottom padding for create button
            }
        }
    }
}