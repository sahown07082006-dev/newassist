package dev.minimalide.engine.model

import kotlinx.serialization.Serializable

@Serializable
enum class SourceLanguage(val label: String, val tag: String) {
    KOTLIN("Kotlin", "KT"),
    JAVA("Java", "JAVA"),
}

@Serializable
enum class TemplateKind(
    val id: String,
    val title: String,
    val description: String,
    val tag: String,
    val supportsJava: Boolean,
    val minSdkFloor: Int,
) {
    BASIC_APP(
        id = "android-basic",
        title = "Empty Views App",
        description = "Dependency-free Android Activity + XML layout that builds offline immediately.",
        tag = "Views",
        supportsJava = true,
        minSdkFloor = 21,
    ),
    MATERIAL_YOU(
        id = "android-material3",
        title = "Material 3 Views App",
        description = "Material You Dynamic Color theme with AppCompatActivity, CoordinatorLayout & FAB.",
        tag = "Material 3",
        supportsJava = true,
        minSdkFloor = 23,
    ),
    JETPACK_COMPOSE(
        id = "android-compose",
        title = "Jetpack Compose App",
        description = "Modern declarative Material 3 Compose UI with edge-to-edge layout.",
        tag = "Compose",
        supportsJava = false,
        minSdkFloor = 23,
    ),
}

@Serializable
data class ProjectConfig(
    val name: String,
    val rootPath: String,
    val packageName: String,
    val language: SourceLanguage,
    val template: TemplateKind,
    val compileSdk: Int = 36,
    val minSdk: Int = 26,
    val targetSdk: Int = 36,
    val composeEnabled: Boolean = template == TemplateKind.JETPACK_COMPOSE,
    val dependencies: List<String> = emptyList(),
)

@Serializable
data class RecentProjectEntry(
    val name: String,
    val rootPath: String,
    val packageName: String,
    val language: SourceLanguage,
    val lastOpenedMillis: Long,
)