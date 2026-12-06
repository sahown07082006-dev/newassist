package dev.minimalide.app.ui.workspace

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.minimalide.app.MinimalIdeApplication
import dev.minimalide.app.daemon.BuildDaemonClient
import dev.minimalide.app.ui.workspace.editor.EditorSession
import dev.minimalide.app.ui.workspace.editor.EditorTabState
import dev.minimalide.app.ui.workspace.editor.languageFor
import dev.minimalide.app.ui.workspace.explorer.FileDialogState
import dev.minimalide.engine.model.ProjectConfig
import dev.minimalide.engine.project.FileNode
import dev.minimalide.engine.project.FileOperations
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class WorkspaceViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MinimalIdeApplication
    private val projectManager = app.projectManager
    val buildDaemonClient = BuildDaemonClient(app)

    init {
        buildDaemonClient.bind()
    }

    override fun onCleared() {
        super.onCleared()
        buildDaemonClient.unbind()
    }

    var projectConfig by mutableStateOf<ProjectConfig?>(null)
        private set

    var fileTree by mutableStateOf<FileNode?>(null)
        private set

    var expandedPaths by mutableStateOf<Set<String>>(emptySet())
        private set

    var showBuildDir by mutableStateOf(false)
        private set

    val openTabs = mutableStateListOf<EditorTabState>()

    var activeTabPath by mutableStateOf<String?>(null)
        private set

    val activeTab: EditorTabState?
        get() = openTabs.firstOrNull { it.filePath == activeTabPath }

    var fileDialogState by mutableStateOf<FileDialogState?>(null)
        private set

    var pendingCloseTabPath by mutableStateOf<String?>(null)
        private set

    var isLoadingProject by mutableStateOf(false)
        private set

    var showFindReplace by mutableStateOf(false)
        private set

    var showBuildConsole by mutableStateOf(false)
        private set

    var isBuilding by mutableStateOf(false)
        private set

    val buildLogs = mutableStateListOf<String>()

    var bannerMessage by mutableStateOf<String?>(null)
        private set

    private var loadedProjectPath: String? = null

    fun loadProject(projectPath: String) {
        if (projectPath.isBlank() || loadedProjectPath == projectPath) return
        loadedProjectPath = projectPath

        viewModelScope.launch {
            isLoadingProject = true
            runCatching {
                withContext(Dispatchers.IO) {
                    val rootDir = File(projectPath)
                    val config = projectManager.openProject(rootDir)
                    val tree = FileOperations.buildFileTree(rootDir, showBuildDir = showBuildDir)
                    config to tree
                }
            }.onSuccess { (config, tree) ->
                projectConfig = config
                fileTree = tree
                openTabs.clear()
                activeTabPath = null
                expandedPaths = collectInitialExpandedPaths(tree)
                openEntryFileIfFound(tree)
            }.onFailure { err ->
                bannerMessage = err.message ?: "Failed to load project"
            }
            isLoadingProject = false
        }
    }

    fun refreshFileTree() {
        val rootPath = projectConfig?.rootPath ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    FileOperations.buildFileTree(File(rootPath), showBuildDir = showBuildDir)
                }
            }.onSuccess { tree ->
                fileTree = tree
            }.onFailure { err ->
                bannerMessage = err.message ?: "Failed to refresh files"
            }
        }
    }

    fun toggleShowBuildDir() {
        showBuildDir = !showBuildDir
        refreshFileTree()
    }

    fun toggleDirectory(node: FileNode) {
        if (!node.isDirectory) return
        expandedPaths = if (node.path in expandedPaths) {
            expandedPaths - node.path
        } else {
            expandedPaths + node.path
        }
    }

    fun openFile(filePath: String) {
        val existing = openTabs.firstOrNull { it.filePath == filePath }
        if (existing != null) {
            activeTabPath = existing.filePath
            return
        }

        val file = File(filePath)
        if (!file.isFile) return
        if (isProbablyBinary(file)) {
            bannerMessage = "Binary file cannot be opened in the text editor: ${file.name}"
            return
        }

        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { FileOperations.readText(file) }
            }.onSuccess { content ->
                val tab = EditorTabState(
                    filePath = file.absolutePath,
                    fileName = file.name,
                    session = EditorSession(
                        initialText = content,
                        language = languageFor(file.name),
                        initialSelection = TextRange(0),
                    ),
                )
                openTabs.add(tab)
                activeTabPath = tab.filePath
            }.onFailure { err ->
                bannerMessage = err.message ?: "Failed to open ${file.name}"
            }
        }
    }

    fun selectTab(filePath: String) {
        if (openTabs.any { it.filePath == filePath }) {
            activeTabPath = filePath
        }
    }

    fun requestCloseTab(filePath: String) {
        val tab = openTabs.firstOrNull { it.filePath == filePath } ?: return
        if (tab.isDirty) {
            pendingCloseTabPath = filePath
        } else {
            closeTabForce(filePath)
        }
    }

    fun dismissClosePrompt() {
        pendingCloseTabPath = null
    }

    fun closeTabForce(filePath: String) {
        pendingCloseTabPath = null
        val idx = openTabs.indexOfFirst { it.filePath == filePath }
        if (idx < 0) return
        openTabs.removeAt(idx)
        if (activeTabPath == filePath) {
            activeTabPath = when {
                openTabs.isEmpty() -> null
                idx < openTabs.size -> openTabs[idx].filePath
                else -> openTabs.last().filePath
            }
        }
    }

    fun saveAndClosePendingTab() {
        val path = pendingCloseTabPath ?: return
        val tab = openTabs.firstOrNull { it.filePath == path } ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    FileOperations.writeText(File(tab.filePath), tab.session.doc.text)
                }
            }.onSuccess {
                tab.session.markSaved()
                closeTabForce(path)
            }.onFailure { err ->
                bannerMessage = err.message ?: "Failed to save ${tab.fileName}"
            }
        }
    }

    fun saveActiveFile() {
        val tab = activeTab ?: return
        saveTab(tab)
    }

    fun saveAllFiles(onDone: (() -> Unit)? = null) {
        val dirtyTabs = openTabs.filter { it.isDirty }
        if (dirtyTabs.isEmpty()) {
            onDone?.invoke()
            return
        }
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    for (tab in dirtyTabs) {
                        FileOperations.writeText(File(tab.filePath), tab.session.doc.text)
                    }
                }
            }.onSuccess {
                for (tab in dirtyTabs) tab.session.markSaved()
                bannerMessage = "Saved ${dirtyTabs.size} file${if (dirtyTabs.size > 1) "s" else ""}"
                onDone?.invoke()
            }.onFailure { err ->
                bannerMessage = err.message ?: "Failed to save files"
            }
        }
    }

    private fun saveTab(tab: EditorTabState) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    FileOperations.writeText(File(tab.filePath), tab.session.doc.text)
                }
            }.onSuccess {
                tab.session.markSaved()
                bannerMessage = "Saved ${tab.fileName}"
            }.onFailure { err ->
                bannerMessage = err.message ?: "Failed to save ${tab.fileName}"
            }
        }
    }

    fun openFileDialog(state: FileDialogState) {
        fileDialogState = state
    }

    fun dismissFileDialog() {
        fileDialogState = null
    }

    fun openNewFileInRoot() {
        val root = projectConfig ?: return
        fileDialogState = FileDialogState.NewFile(root.rootPath, root.name)
    }

    fun openNewFolderInRoot() {
        val root = projectConfig ?: return
        fileDialogState = FileDialogState.NewFolder(root.rootPath, root.name)
    }

    fun createFile(parentDirPath: String, fileName: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val parent = File(parentDirPath)
                    val initialContent = buildStarterContent(parent, fileName)
                    FileOperations.createFile(parent, fileName, initialContent)
                }
            }.onSuccess { created ->
                expandedPaths = expandedPaths + parentDirPath
                refreshFileTree()
                openFile(created.absolutePath)
            }.onFailure { err ->
                bannerMessage = err.message ?: "Could not create file"
            }
        }
    }

    fun createFolder(parentDirPath: String, folderName: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    FileOperations.createDirectory(File(parentDirPath), folderName)
                }
            }.onSuccess { created ->
                expandedPaths = expandedPaths + parentDirPath + created.absolutePath
                refreshFileTree()
            }.onFailure { err ->
                bannerMessage = err.message ?: "Could not create folder"
            }
        }
    }

    fun renameEntry(node: FileNode, newName: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    FileOperations.rename(File(node.path), newName)
                }
            }.onSuccess { dest ->
                val oldPath = node.path
                val newPath = dest.absolutePath
                updateTabsAfterRename(oldPath, newPath, dest.name, node.isDirectory)
                refreshFileTree()
            }.onFailure { err ->
                bannerMessage = err.message ?: "Rename failed"
            }
        }
    }

    fun deleteEntry(node: FileNode) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    FileOperations.delete(File(node.path))
                }
            }.onSuccess {
                val targetPath = node.path
                val affected = openTabs.filter {
                    it.filePath == targetPath || (node.isDirectory && it.filePath.startsWith("$targetPath${File.separator}"))
                }.map { it.filePath }
                for (path in affected) closeTabForce(path)
                refreshFileTree()
            }.onFailure { err ->
                bannerMessage = err.message ?: "Delete failed"
            }
        }
    }

    fun toggleFindReplace() {
        showFindReplace = !showFindReplace
    }

    fun closeFindReplace() {
        showFindReplace = false
    }

    fun setBuildConsoleVisible(visible: Boolean) {
        showBuildConsole = visible
    }

    fun triggerBuildShell() {
        val rootPath = projectConfig?.rootPath ?: loadedProjectPath
        if (rootPath.isNullOrBlank()) {
            bannerMessage = "No project loaded"
            return
        }
        saveAllFiles {
            showBuildConsole = true
            buildDaemonClient.startBuild(rootPath)
        }
    }

    fun clearBanner() {
        bannerMessage = null
    }

    private fun updateTabsAfterRename(oldPath: String, newPath: String, newName: String, isDir: Boolean) {
        for (i in openTabs.indices) {
            val tab = openTabs[i]
            if (!isDir && tab.filePath == oldPath) {
                openTabs[i] = EditorTabState(newPath, newName, tab.session)
                if (activeTabPath == oldPath) activeTabPath = newPath
            } else if (isDir && tab.filePath.startsWith("$oldPath${File.separator}")) {
                val updatedPath = newPath + tab.filePath.removePrefix(oldPath)
                openTabs[i] = EditorTabState(updatedPath, tab.fileName, tab.session)
                if (activeTabPath == tab.filePath) activeTabPath = updatedPath
            }
        }
    }

    private fun buildStarterContent(parentDir: File, fileName: String): String {
        val pkg = inferPackageFromDir(parentDir)
        return when {
            fileName.endsWith(".kt") -> buildString {
                if (pkg != null) appendLine("package $pkg\n")
                val className = fileName.removeSuffix(".kt")
                if (className.firstOrNull()?.isUpperCase() == true) {
                    appendLine("class $className {")
                    appendLine("}")
                }
            }
            fileName.endsWith(".java") -> buildString {
                if (pkg != null) appendLine("package $pkg;\n")
                val className = fileName.removeSuffix(".java")
                appendLine("public class $className {")
                appendLine("}")
            }
            fileName.endsWith(".xml") -> """
                <?xml version="1.0" encoding="utf-8"?>
                <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                    android:layout_width="match_parent"
                    android:layout_height="match_parent"
                    android:orientation="vertical">

                </LinearLayout>
            """.trimIndent() + "\n"
            else -> ""
        }
    }

    private fun inferPackageFromDir(dir: File): String? {
        val normalized = dir.absolutePath.replace('\\', '/')
        val markers = listOf("/src/main/kotlin/", "/src/main/java/")
        for (marker in markers) {
            val idx = normalized.indexOf(marker)
            if (idx >= 0) {
                val sub = normalized.substring(idx + marker.length).trim('/')
                if (sub.isNotEmpty()) return sub.replace('/', '.')
            }
        }
        return null
    }

    private fun collectInitialExpandedPaths(root: FileNode): Set<String> {
        val expanded = HashSet<String>()
        fun walk(node: FileNode, depth: Int) {
            if (!node.isDirectory) return
            val name = node.name
            val shouldExpand = depth <= 2 ||
                name in setOf("app", "src", "main", "kotlin", "java", "res", "layout", "values") ||
                node.children.size == 1
            if (shouldExpand) {
                expanded.add(node.path)
                for (child in node.children) walk(child, depth + 1)
            }
        }
        expanded.add(root.path)
        for (child in root.children) walk(child, 1)
        return expanded
    }

    private fun openEntryFileIfFound(tree: FileNode) {
        val allFiles = ArrayList<FileNode>()
        fun collect(node: FileNode) {
            if (!node.isDirectory) allFiles.add(node)
            else node.children.forEach(::collect)
        }
        collect(tree)

        val preferred = allFiles.firstOrNull { it.name == "MainActivity.kt" }
            ?: allFiles.firstOrNull { it.name == "MainActivity.java" }
            ?: allFiles.firstOrNull { it.name == "AndroidManifest.xml" }
            ?: allFiles.firstOrNull { it.path.endsWith("app/build.gradle.kts") || it.path.endsWith("app/build.gradle") }
            ?: allFiles.firstOrNull { it.name.endsWith(".kt") || it.name.endsWith(".java") }
            ?: allFiles.firstOrNull()

        preferred?.let { openFile(it.path) }
    }

    private fun isProbablyBinary(file: File): Boolean {
        val ext = file.extension.lowercase()
        return ext in setOf("png", "jpg", "jpeg", "webp", "gif", "jar", "dex", "apk", "so", "zip", "ttf", "otf")
    }
}