package dev.minimalide.app.ui.create

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.minimalide.app.MinimalIdeApplication
import dev.minimalide.engine.model.SourceLanguage
import dev.minimalide.engine.model.TemplateKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CreateProjectUiState(
    val appName: String = "My Application",
    val packageName: String = "com.example.myapplication",
    val selectedTemplate: TemplateKind = TemplateKind.BASIC_APP,
    val selectedLanguage: SourceLanguage = SourceLanguage.KOTLIN,
    val minSdk: Int = 26,
    val isPackageEditedManually: Boolean = false,
    val isCreating: Boolean = false,
    val errorMessage: String? = null,
)

class CreateProjectViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MinimalIdeApplication
    private val projectManager = app.projectManager

    private val _uiState = MutableStateFlow(CreateProjectUiState())
    val uiState: StateFlow<CreateProjectUiState> = _uiState.asStateFlow()

    fun onAppNameChanged(newName: String) {
        val sanitizedPkgPart = newName.lowercase().replace(Regex("[^a-z0-9]"), "")
        _uiState.update { current ->
            current.copy(
                appName = newName,
                packageName = if (current.isPackageEditedManually) current.packageName
                else "com.example.${sanitizedPkgPart.ifEmpty { "app" }}",
            )
        }
    }

    fun onPackageNameChanged(newPkg: String) {
        _uiState.update { it.copy(packageName = newPkg, isPackageEditedManually = true) }
    }

    fun onTemplateSelected(template: TemplateKind) {
        _uiState.update {
            it.copy(
                selectedTemplate = template,
                selectedLanguage = if (!template.supportsJava) SourceLanguage.KOTLIN else it.selectedLanguage,
                minSdk = it.minSdk.coerceAtLeast(template.minSdkFloor),
            )
        }
    }

    fun onLanguageSelected(language: SourceLanguage) {
        if (_uiState.value.selectedTemplate.supportsJava || language == SourceLanguage.KOTLIN) {
            _uiState.update { it.copy(selectedLanguage = language) }
        }
    }

    fun onMinSdkSelected(sdk: Int) {
        _uiState.update { it.copy(minSdk = sdk) }
    }

    fun createProject(onSuccess: (String) -> Unit) {
        val state = _uiState.value
        val nameTrimmed = state.appName.trim()
        val pkgTrimmed = state.packageName.trim()

        if (nameTrimmed.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Application name cannot be empty") }
            return
        }
        if (!Regex("^[a-z][a-z0-9_]*(\\.[a-z0-9_]+)+$").matches(pkgTrimmed)) {
            _uiState.update { it.copy(errorMessage = "Invalid package name format (e.g. com.example.app)") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isCreating = true, errorMessage = null) }
            runCatching {
                val config = projectManager.createProject(
                    appName = nameTrimmed,
                    packageName = pkgTrimmed,
                    template = state.selectedTemplate,
                    language = state.selectedLanguage,
                    minSdk = state.minSdk,
                )
                onSuccess(config.rootPath)
            }.onFailure { err ->
                _uiState.update { it.copy(isCreating = false, errorMessage = err.message ?: "Failed to create project") }
            }
        }
    }
}