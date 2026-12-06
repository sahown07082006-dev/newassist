package dev.minimalide.app.ui.workspace.build

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.minimalide.app.daemon.BuildConsoleState
import dev.minimalide.app.ui.design.components.BuildStatusCard
import dev.minimalide.app.ui.design.components.CountBadge
import dev.minimalide.app.ui.design.components.Eyebrow
import dev.minimalide.app.ui.design.components.IdeIcons
import dev.minimalide.app.ui.design.components.PillChip
import dev.minimalide.app.ui.design.theme.IdeCodeFontFamily
import dev.minimalide.app.ui.design.theme.IdeShapes
import dev.minimalide.engine.build.BuildDiagnostic
import dev.minimalide.engine.build.BuildSeverity
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuildConsoleSheet(
    state: BuildConsoleState,
    onDismiss: () -> Unit,
    onNavigateToError: (File, Int) -> Unit,
    onInstallApk: (String) -> Unit,
    onSaveApk: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableStateOf(0) } // 0: Steps/Summary, 1: Problems, 2: Raw Logs
    val logListState = rememberLazyListState()

    LaunchedEffect(state.logs.size) {
        if (state.logs.isNotEmpty()) {
            logListState.animateScrollToItem(state.logs.lastIndex)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = IdeShapes.BottomSheet,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 20.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("Build Output", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = if (state.isBuilding) state.currentStep.label else if (state.isSuccess == true) "Completed in ${state.durationMs}ms" else "Ready",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(IdeIcons.Close, contentDescription = "Close")
                }
            }

            if (state.isBuilding) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(14.dp))

            // Navigation Chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip(
                    label = "Summary",
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                )
                PillChip(
                    label = "Problems (${state.diagnostics.size})",
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                )
                PillChip(
                    label = "Raw Logs",
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                )
            }

            Spacer(Modifier.height(12.dp))

            // Tab Content
            when (selectedTab) {
                0 -> SummaryTab(state, onInstallApk, onSaveApk)
                1 -> ProblemsTab(state.diagnostics, onNavigateToError)
                2 -> RawLogsTab(state.logs, logListState)
            }
        }
    }
}

@Composable
private fun SummaryTab(
    state: BuildConsoleState,
    onInstallApk: (String) -> Unit,
    onSaveApk: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        state.isSuccess?.let { success ->
            BuildStatusCard(
                title = if (success) "Build Succeeded" else "Build Failed",
                detail = if (success) "APK generated and signed cleanly." else "Check problems tab for compilation errors.",
                isError = !success,
                isSuccess = success,
                onInstallApk = if (success && state.lastApkPath != null) { { onInstallApk(state.lastApkPath) } } else null,
                onSaveApk = if (success && state.lastApkPath != null) { { onSaveApk(state.lastApkPath) } } else null,
            )
        }

        Eyebrow(text = "Current Stage")
        Surface(
            shape = IdeShapes.ProjectCard,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (state.isBuilding) MaterialTheme.colorScheme.primary else Color.Gray),
                )
                Text(
                    text = state.currentStep.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun ProblemsTab(
    diagnostics: List<BuildDiagnostic>,
    onNavigateToError: (File, Int) -> Unit,
) {
    if (diagnostics.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("No errors or warnings", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
        }
        return
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(diagnostics) { diag ->
            Surface(
                onClick = {
                    if (diag.file != null && diag.line > 0) {
                        onNavigateToError(diag.file, diag.line)
                    }
                },
                shape = IdeShapes.ProjectCard,
                color = if (diag.severity == BuildSeverity.ERROR) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = if (diag.severity == BuildSeverity.ERROR) IdeIcons.Close else IdeIcons.ErrorOutline,
                        contentDescription = null,
                        tint = if (diag.severity == BuildSeverity.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = diag.message,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (diag.severity == BuildSeverity.ERROR) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                        )
                        diag.file?.let { file ->
                            Text(
                                text = "${file.name}:${diag.line}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = IdeCodeFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RawLogsTab(
    logs: List<String>,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    Surface(
        shape = IdeShapes.ProjectCard,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.padding(12.dp),
        ) {
            items(logs) { line ->
                val color = when {
                    line.contains("error:", ignoreCase = true) -> MaterialTheme.colorScheme.error
                    line.contains("warn", ignoreCase = true) -> Color(0xFFE6A23C)
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = IdeCodeFontFamily),
                    color = color,
                )
            }
        }
    }
}