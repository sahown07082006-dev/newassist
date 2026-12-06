package dev.minimalide.app.ui.workspace

import dev.minimalide.app.installer.ApkInstaller
import java.io.File

import androidx.compose.ui.graphics.vector.path
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.minimalide.app.ui.design.components.IdeIcons
import dev.minimalide.app.ui.design.components.PrimaryActionButton
import dev.minimalide.app.ui.design.theme.LocalSyntaxColors
import dev.minimalide.app.ui.workspace.build.BuildConsoleSheet
import dev.minimalide.app.ui.workspace.editor.CodeEditor
import dev.minimalide.app.ui.workspace.editor.EditorTabsStrip
import dev.minimalide.app.ui.workspace.editor.FindOptions
import dev.minimalide.app.ui.workspace.editor.FindReplaceBar
import dev.minimalide.app.ui.workspace.editor.SymbolAction
import dev.minimalide.app.ui.workspace.editor.SymbolBar
import dev.minimalide.app.ui.workspace.editor.SymbolBarTrackpad
import dev.minimalide.app.ui.workspace.editor.findMatches
import dev.minimalide.app.ui.workspace.editor.matchIndexFrom
import dev.minimalide.app.ui.workspace.explorer.FileActionDialogsHost
import dev.minimalide.app.ui.workspace.explorer.FileExplorerDrawerSheet
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceScreen(
    projectPath: String,
    onNavigateHome: () -> Unit,
    viewModel: WorkspaceViewModel = viewModel(),
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val buildState by viewModel.buildDaemonClient.consoleState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(projectPath) {
        viewModel.loadProject(projectPath)
    }

    val banner = viewModel.bannerMessage
    LaunchedEffect(banner) {
        if (banner != null) {
            snackbarHostState.showSnackbar(banner)
            viewModel.clearBanner()
        }
    }

    val activeTab = viewModel.activeTab
    val activeSession = activeTab?.session
    val dirtyPaths = viewModel.openTabs.filter { it.isDirty }.mapTo(HashSet()) { it.filePath }

    // Find & Replace state for the active editor
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var replaceMode by remember { mutableStateOf(false) }
    var findOptions by remember { mutableStateOf(FindOptions()) }
    var currentMatchIndex by remember { mutableIntStateOf(-1) }

    val regexError = remember(findQuery, findOptions.regex) {
        findOptions.regex && findQuery.isNotEmpty() && runCatching { Regex(findQuery) }.isFailure
    }

    val matches = remember(
        activeSession,
        activeSession?.textRevision,
        viewModel.showFindReplace,
        findQuery,
        findOptions,
    ) {
        if (!viewModel.showFindReplace || activeSession == null || findQuery.isEmpty()) {
            emptyList()
        } else {
            findMatches(activeSession.doc.chars, findQuery, findOptions)
        }
    }

    LaunchedEffect(matches, activeSession) {
        currentMatchIndex = if (matches.isEmpty() || activeSession == null) {
            -1
        } else {
            matchIndexFrom(matches, activeSession.selection.min)
        }
    }

    fun jumpToMatch(index: Int) {
        val s = activeSession ?: return
        val m = matches.getOrNull(index) ?: return
        currentMatchIndex = index
        s.setSelectionRange(m.start, m.end)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            FileExplorerDrawerSheet(
                projectName = viewModel.projectConfig?.name ?: "Project",
                packageName = viewModel.projectConfig?.packageName.orEmpty(),
                rootNode = viewModel.fileTree,
                expandedPaths = viewModel.expandedPaths,
                activeFilePath = viewModel.activeTabPath,
                dirtyFilePaths = dirtyPaths,
                showBuildDir = viewModel.showBuildDir,
                onToggleShowBuildDir = viewModel::toggleShowBuildDir,
                onToggleExpand = viewModel::toggleDirectory,
                onOpenFile = { node ->
                    viewModel.openFile(node.path)
                    scope.launch { drawerState.close() }
                },
                onShowActions = { node ->
                    viewModel.openFileDialog(
                        dev.minimalide.app.ui.workspace.explorer.FileDialogState.ActionMenu(node),
                    )
                },
                onNewFileInRoot = viewModel::openNewFileInRoot,
                onNewFolderInRoot = viewModel::openNewFolderInRoot,
                onRefreshTree = viewModel::refreshFileTree,
            )
        },
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(WorkspaceIcons.Menu, contentDescription = "Explorer")
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = viewModel.projectConfig?.name ?: "Workspace",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val subtitle = activeTab?.let {
                                if (it.isDirty) "${it.fileName} • modified" else it.fileName
                            } ?: (viewModel.projectConfig?.packageName ?: "No file open")
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        if (activeSession != null) {
                            IconButton(
                                onClick = { activeSession.undo() },
                                enabled = activeSession.canUndo,
                            ) {
                                Icon(WorkspaceIcons.Undo, contentDescription = "Undo")
                            }
                            IconButton(
                                onClick = { activeSession.redo() },
                                enabled = activeSession.canRedo,
                            ) {
                                Icon(WorkspaceIcons.Redo, contentDescription = "Redo")
                            }
                            IconButton(
                                onClick = viewModel::saveActiveFile,
                                enabled = activeTab.isDirty,
                            ) {
                                Icon(
                                    imageVector = WorkspaceIcons.Save,
                                    contentDescription = "Save",
                                    tint = if (activeTab.isDirty) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    },
                                )
                            }
                            IconButton(onClick = viewModel::toggleFindReplace) {
                                Icon(WorkspaceIcons.Search, contentDescription = "Find and Replace")
                            }
                        }
                        IconButton(onClick = { viewModel.setBuildConsoleVisible(true) }) {
                            Icon(IdeIcons.Terminal, contentDescription = "Build Console")
                        }
                        IconButton(onClick = viewModel::triggerBuildShell) {
                            Icon(
                                imageVector = IdeIcons.Play,
                                contentDescription = "Build & Run",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(onClick = onNavigateHome) {
                            Icon(IdeIcons.Close, contentDescription = "Exit Workspace")
                        }
                    },
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                EditorTabsStrip(
                    tabs = viewModel.openTabs,
                    activeTabPath = viewModel.activeTabPath,
                    onSelectTab = viewModel::selectTab,
                    onCloseTab = viewModel::requestCloseTab,
                )

                AnimatedVisibility(visible = viewModel.showFindReplace && activeSession != null) {
                    FindReplaceBar(
                        query = findQuery,
                        replace = replaceQuery,
                        replaceMode = replaceMode,
                        options = findOptions,
                        matchCount = matches.size,
                        currentIndex = currentMatchIndex,
                        regexError = regexError,
                        onQueryChange = { findQuery = it },
                        onReplaceChange = { replaceQuery = it },
                        onToggleReplaceMode = { replaceMode = !replaceMode },
                        onOptionsChange = { findOptions = it },
                        onPrev = {
                            if (matches.isNotEmpty()) {
                                val prev = if (currentMatchIndex <= 0) matches.lastIndex else currentMatchIndex - 1
                                jumpToMatch(prev)
                            }
                        },
                        onNext = {
                            if (matches.isNotEmpty()) {
                                val next = if (currentMatchIndex >= matches.lastIndex) 0 else currentMatchIndex + 1
                                jumpToMatch(next)
                            }
                        },
                        onReplaceOne = {
                            val s = activeSession ?: return@FindReplaceBar
                            val m = matches.getOrNull(currentMatchIndex) ?: return@FindReplaceBar
                            s.replaceRange(m.start, m.end, replaceQuery, TextRange(m.start + replaceQuery.length))
                        },
                        onReplaceAll = {
                            val s = activeSession ?: return@FindReplaceBar
                            if (matches.isEmpty()) return@FindReplaceBar
                            s.beginBatch()
                            for (m in matches.sortedByDescending { it.start }) {
                                s.replaceRange(m.start, m.end, replaceQuery, TextRange(m.start + replaceQuery.length))
                            }
                            s.endBatch()
                        },
                        onClose = viewModel::closeFindReplace,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(LocalSyntaxColors.current.editorBackground),
                ) {
                    when {
                        viewModel.isLoadingProject -> {
                            CircularProgressIndicator(Modifier.align(Alignment.Center))
                        }

                        activeSession != null -> {
                            CodeEditor(
                                session = activeSession,
                                findMatches = matches,
                                currentMatchIndex = currentMatchIndex,
                                onFindRequest = {
                                    if (!viewModel.showFindReplace) viewModel.toggleFindReplace()
                                },
                                onSaveRequest = viewModel::saveActiveFile,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        else -> {
                            EmptyEditorPlaceholder(
                                onOpenExplorer = { scope.launch { drawerState.open() } },
                                onNewFile = viewModel::openNewFileInRoot,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }
                }

                if (activeSession != null) {
                    val trackpad = remember(activeSession) {
                        object : SymbolBarTrackpad {
                            override fun begin() = activeSession.beginFloatingCaret()
                            override fun move(columns: Float, lines: Float) =
                                activeSession.moveFloatingCaret(columns, lines)
                            override fun end() = activeSession.endFloatingCaret()
                        }
                    }
                    SymbolBar(
                        onSymbol = { sym -> activeSession.commitText(sym) },
                        onAction = { action ->
                            when (action) {
                                SymbolAction.TAB -> {
                                    if (!activeSession.tabOut()) activeSession.indent()
                                }
                                SymbolAction.COMMENT -> activeSession.toggleComment()
                                SymbolAction.DUPLICATE_LINE -> activeSession.duplicateSelection()
                                SymbolAction.MOVE_LINE_UP -> activeSession.moveLines(-1)
                                SymbolAction.MOVE_LINE_DOWN -> activeSession.moveLines(1)
                            }
                        },
                        onHideKeyboard = { activeSession.ime.hide() },
                        trackpad = trackpad,
                    )
                }
            }
        }
    }

    FileActionDialogsHost(
        state = viewModel.fileDialogState,
        onDismiss = viewModel::dismissFileDialog,
        onRequestDialog = viewModel::openFileDialog,
        onCreateFile = viewModel::createFile,
        onCreateFolder = viewModel::createFolder,
        onRename = viewModel::renameEntry,
        onDelete = viewModel::deleteEntry,
    )

    val pendingPath = viewModel.pendingCloseTabPath
    if (pendingPath != null) {
        val tabName = viewModel.openTabs.firstOrNull { it.filePath == pendingPath }?.fileName ?: "file"
        AlertDialog(
            onDismissRequest = viewModel::dismissClosePrompt,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text("Unsaved changes") },
            text = { Text("Save changes to $tabName before closing?") },
            confirmButton = {
                Button(onClick = viewModel::saveAndClosePendingTab) {
                    Text("Save")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = viewModel::dismissClosePrompt) {
                        Text("Cancel")
                    }
                    OutlinedButton(onClick = { viewModel.closeTabForce(pendingPath) }) {
                        Text("Discard", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
        )
    }

    if (viewModel.showBuildConsole) {
    BuildConsoleSheet(
        state = buildState,
        onDismiss = { viewModel.setBuildConsoleVisible(false) },
        onNavigateToError = { file, _ ->
            viewModel.openFile(file.absolutePath)
            viewModel.setBuildConsoleVisible(false)
        },
        onInstallApk = { apkPath ->
            runCatching { ApkInstaller.installApk(context, File(apkPath)) }
        },
        onSaveApk = { },
    )
}
}

@Composable
private fun EmptyEditorPlaceholder(
    onOpenExplorer: () -> Unit,
    onNewFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = IdeIcons.Code,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "No file open",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Open a file from the Project Explorer or create a new source file.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryActionButton(
                label = "Explorer",
                icon = IdeIcons.FolderOpen,
                onClick = onOpenExplorer,
            )
            OutlinedButton(
                onClick = onNewFile,
                modifier = Modifier.height(60.dp),
            ) {
                Icon(IdeIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("New File")
            }
        }
    }
}

private object WorkspaceIcons {
    val Menu: ImageVector by lazy {
        vector("Menu") {
            moveTo(3f, 18f); lineTo(21f, 18f); lineTo(21f, 16f); lineTo(3f, 16f); close()
            moveTo(3f, 13f); lineTo(21f, 13f); lineTo(21f, 11f); lineTo(3f, 11f); close()
            moveTo(3f, 6f); lineTo(3f, 8f); lineTo(21f, 8f); lineTo(21f, 6f); close()
        }
    }

    val Undo: ImageVector by lazy {
        vector("Undo") {
            moveTo(12.5f, 8f); curveTo(9.85f, 8f, 7.45f, 8.99f, 5.6f, 10.6f)
            lineTo(2f, 7f); lineTo(2f, 16f); lineTo(11f, 16f); lineTo(7.38f, 12.38f)
            curveTo(8.77f, 11.22f, 10.54f, 10.5f, 12.5f, 10.5f)
            curveTo(16.04f, 10.5f, 19.05f, 12.81f, 20.1f, 16f); lineTo(22.47f, 15.22f)
            curveTo(21.08f, 11.03f, 17.15f, 8f, 12.5f, 8f); close()
        }
    }

    val Redo: ImageVector by lazy {
        vector("Redo") {
            moveTo(18.4f, 10.6f); curveTo(16.55f, 8.99f, 14.15f, 8f, 11.5f, 8f)
            curveTo(6.85f, 8f, 2.92f, 11.03f, 1.54f, 15.22f); lineTo(3.9f, 16f)
            curveTo(4.95f, 12.81f, 7.95f, 10.5f, 11.5f, 10.5f)
            curveTo(13.45f, 10.5f, 15.23f, 11.22f, 16.62f, 12.38f)
            lineTo(13f, 16f); lineTo(22f, 16f); lineTo(22f, 7f); close()
        }
    }

    val Save: ImageVector by lazy {
        vector("Save") {
            moveTo(17f, 3f); lineTo(5f, 3f); curveTo(3.89f, 3f, 3f, 3.9f, 3f, 5f)
            lineTo(3f, 19f); curveTo(3f, 20.1f, 3.89f, 21f, 5f, 21f); lineTo(19f, 21f)
            curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f); lineTo(21f, 7f); close()
            moveTo(12f, 19f); curveTo(10.34f, 19f, 9f, 17.66f, 9f, 16f)
            curveTo(9f, 14.34f, 10.34f, 13f, 12f, 13f); curveTo(13.66f, 13f, 15f, 14.34f, 15f, 16f)
            curveTo(15f, 17.66f, 13.66f, 19f, 12f, 19f); close()
            moveTo(15f, 9f); lineTo(5f, 9f); lineTo(5f, 5f); lineTo(15f, 5f); close()
        }
    }

    val Search: ImageVector by lazy {
        vector("Search") {
            moveTo(15.5f, 14f); lineTo(14.71f, 14f); lineTo(14.43f, 13.73f)
            curveTo(15.41f, 12.59f, 16f, 11.11f, 16f, 9.5f)
            curveTo(16f, 5.91f, 13.09f, 3f, 9.5f, 3f)
            curveTo(5.91f, 3f, 3f, 5.91f, 3f, 9.5f)
            curveTo(3f, 13.09f, 5.91f, 16f, 9.5f, 16f)
            curveTo(11.11f, 16f, 12.59f, 15.41f, 13.73f, 14.43f)
            lineTo(14f, 14.71f); lineTo(14f, 15.5f); lineTo(19f, 20.49f)
            lineTo(20.49f, 19f); close()
            moveTo(9.5f, 14f); curveTo(7.01f, 14f, 5f, 11.99f, 5f, 9.5f)
            curveTo(5f, 7.01f, 7.01f, 5f, 9.5f, 5f)
            curveTo(11.99f, 5f, 14f, 7.01f, 14f, 9.5f)
            curveTo(14f, 11.99f, 11.99f, 14f, 9.5f, 14f); close()
        }
    }

    private fun vector(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(fill = SolidColor(Color.Black), pathBuilder = block).build()
}