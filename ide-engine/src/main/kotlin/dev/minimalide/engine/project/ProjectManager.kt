package dev.minimalide.engine.project

import dev.minimalide.engine.model.ProjectConfig
import dev.minimalide.engine.model.RecentProjectEntry
import dev.minimalide.engine.model.RecentProjectsStore
import dev.minimalide.engine.model.SourceLanguage
import dev.minimalide.engine.model.TemplateKind
import java.io.File

class ProjectManager(
    val projectsRootDir: File,
    private val recentStore: RecentProjectsStore,
) {
    init {
        projectsRootDir.mkdirs()
    }

    fun listRecentProjects(): List<RecentProjectEntry> = recentStore.load()

    fun removeFromRecent(rootPath: String) = recentStore.remove(rootPath)

    fun createProject(
        appName: String,
        packageName: String,
        template: TemplateKind,
        language: SourceLanguage,
        minSdk: Int = AndroidTemplates.DEFAULT_MIN_SDK,
        targetSdk: Int = AndroidTemplates.LATEST_COMPILE_SDK,
    ): ProjectConfig {
        val folderName = sanitizeFolderName(appName)
        val projectDir = File(projectsRootDir, folderName)
        require(!projectDir.exists()) { "A project folder named '$folderName' already exists." }

        val config = AndroidTemplates.generate(
            rootDir = projectDir,
            appName = appName,
            packageName = packageName,
            template = template,
            language = language,
            minSdk = minSdk,
            targetSdk = targetSdk,
        )
        recentStore.recordOpen(
            RecentProjectEntry(
                name = config.name,
                rootPath = config.rootPath,
                packageName = config.packageName,
                language = config.language,
                lastOpenedMillis = System.currentTimeMillis(),
            ),
        )
        return config
    }

    fun openProject(rootDir: File): ProjectConfig {
        require(rootDir.isDirectory) { "Project directory not found: ${rootDir.absolutePath}" }
        val config = detectProjectConfig(rootDir)
        recentStore.recordOpen(
            RecentProjectEntry(
                name = config.name,
                rootPath = config.rootPath,
                packageName = config.packageName,
                language = config.language,
                lastOpenedMillis = System.currentTimeMillis(),
            ),
        )
        return config
    }

    fun detectProjectConfig(rootDir: File): ProjectConfig {
        val gradleFile = listOf("app/build.gradle.kts", "app/build.gradle", "build.gradle.kts", "build.gradle")
            .map { File(rootDir, it) }
            .firstOrNull { it.isFile }
        val gradleText = gradleFile?.readText().orEmpty()

        val manifestFile = listOf("app/src/main/AndroidManifest.xml", "src/main/AndroidManifest.xml")
            .map { File(rootDir, it) }
            .firstOrNull { it.isFile }
        val manifestText = manifestFile?.readText().orEmpty()

        val pkg = Regex("""namespace\s*=?\s*["']([^"']+)["']""").find(gradleText)?.groupValues?.get(1)
            ?: Regex("""applicationId\s*=?\s*["']([^"']+)["']""").find(gradleText)?.groupValues?.get(1)
            ?: Regex("""package\s*=\s*["']([^"']+)["']""").find(manifestText)?.groupValues?.get(1)
            ?: "com.example.app"

        val compileSdk = Regex("""compileSdk\s*=?\s*(\d+)""").find(gradleText)?.groupValues?.get(1)?.toIntOrNull()
            ?: AndroidTemplates.LATEST_COMPILE_SDK
        val minSdk = Regex("""minSdk\s*=?\s*(\d+)""").find(gradleText)?.groupValues?.get(1)?.toIntOrNull()
            ?: AndroidTemplates.DEFAULT_MIN_SDK
        val targetSdk = Regex("""targetSdk\s*=?\s*(\d+)""").find(gradleText)?.groupValues?.get(1)?.toIntOrNull()
            ?: compileSdk

        val composeEnabled = gradleText.contains("compose = true") || gradleText.contains("compose true")
        val hasKotlin = File(rootDir, "app/src/main/kotlin").walkTopDown().any { it.extension == "kt" } ||
            File(rootDir, "app/src/main/java").walkTopDown().any { it.extension == "kt" } ||
            gradleText.contains("kotlin")

        val deps = Regex("""implementation\s*\(\s*["']([^"']+)["']\s*\)""")
            .findAll(gradleText)
            .map { it.groupValues[1] }
            .toList()

        val template = when {
            composeEnabled -> TemplateKind.JETPACK_COMPOSE
            deps.any { it.contains("com.google.android.material:material") } -> TemplateKind.MATERIAL_YOU
            else -> TemplateKind.BASIC_APP
        }

        return ProjectConfig(
            name = rootDir.name,
            rootPath = rootDir.absolutePath,
            packageName = pkg,
            language = if (hasKotlin) SourceLanguage.KOTLIN else SourceLanguage.JAVA,
            template = template,
            compileSdk = compileSdk,
            minSdk = minSdk,
            targetSdk = targetSdk,
            composeEnabled = composeEnabled,
            dependencies = deps,
        )
    }

    private fun sanitizeFolderName(name: String): String =
        name.trim().replace(Regex("[^A-Za-z0-9._-]"), "_").ifEmpty { "MyAndroidApp" }
}