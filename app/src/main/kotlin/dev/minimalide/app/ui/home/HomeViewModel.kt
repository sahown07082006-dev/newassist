package dev.minimalide.app.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.minimalide.app.MinimalIdeApplication
import dev.minimalide.engine.model.RecentProjectEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HomeUiState(
    val isLoading: Boolean = true,
    val recentProjects: List<RecentProjectEntry> = emptyList(),
    val errorMessage: String? = null,
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MinimalIdeApplication
    private val projectManager = app.projectManager

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val list = projectManager.listRecentProjects()
            _uiState.update { it.copy(isLoading = false, recentProjects = list) }
        }
    }

    fun removeProject(rootPath: String) {
        projectManager.removeFromRecent(rootPath)
        refresh()
    }

    fun openDirectory(dir: File, onSuccess: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val config = projectManager.openProject(dir)
                onSuccess(config.rootPath)
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Failed to open project") }
            }
        }
    }

    fun formatLastOpened(millis: Long): String {
        val now = System.currentTimeMillis()
        val diff = now - millis
        val minutes = diff / (1000 * 60)
        val hours = minutes / 60
        val days = hours / 24

        return when {
            minutes < 2 -> "Just now"
            minutes < 60 -> "$minutes minutes ago"
            hours < 24 -> "$hours hour${if (hours > 1) "s" else ""} ago"
            days < 7 -> "$days day${if (days > 1) "s" else ""} ago"
            else -> SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(millis))
        }
    }
}