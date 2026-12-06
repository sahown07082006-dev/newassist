package dev.minimalide.engine.project

import dev.minimalide.engine.model.ProjectConfig
import dev.minimalide.engine.model.SourceLanguage
import dev.minimalide.engine.model.TemplateKind
import java.io.File

object GradleScriptImporter {

    fun importFromFolder(projectDir: File): ProjectConfig? {
        val appBuildGradle = File(projectDir, "app/build.gradle.kts").takeIf { it.exists() }
            ?: File(projectDir, "app/build.gradle").takeIf { it.exists() }
            ?: return null

        val text = appBuildGradle.readText()

        val pkgRegex = Regex("""(?:applicationId|namespace)\s*=?\s*["']([^"']+)["']""")
        val packageName = pkgRegex.find(text)?.groupValues?.get(1) ?: "com.example.${projectDir.name.lowercase()}"

        val minSdkRegex = Regex("""minSdk(?:Version)?\s*=?\s*(\d+)""")
        val minSdk = minSdkRegex.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 26

        val targetSdkRegex = Regex("""targetSdk(?:Version)?\s*=?\s*(\d+)""")
        val targetSdk = targetSdkRegex.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 36

        val compileSdkRegex = Regex("""compileSdk(?:Version)?\s*=?\s*(\d+)""")
        val compileSdk = compileSdkRegex.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 36

        val depRegex = Regex("""implementation\s*\(?["']([^"':]+:[^"':]+:[^"':]+)["']\)?""")
        val dependencies = depRegex.findAll(text).map { it.groupValues[1] }.distinct().toList()

        val isKotlin = File(projectDir, "app/src/main/kotlin").isDirectory || text.contains("kotlin")
        val isCompose = text.contains("compose = true") || text.contains("androidx.compose")

        return ProjectConfig(
            name = projectDir.name,
            rootPath = projectDir.absolutePath,
            packageName = packageName,
            language = if (isKotlin) SourceLanguage.KOTLIN else SourceLanguage.JAVA,
            template = if (isCompose) TemplateKind.JETPACK_COMPOSE else TemplateKind.BASIC_APP,
            compileSdk = compileSdk,
            minSdk = minSdk,
            targetSdk = targetSdk,
            composeEnabled = isCompose,
            dependencies = dependencies,
        )
    }
}
