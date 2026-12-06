package dev.minimalide.app

import android.app.Application
import android.content.Context
import dev.minimalide.engine.model.RecentProjectsStore
import dev.minimalide.engine.project.ProjectManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

class MinimalIdeApplication : Application() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var projectManager: ProjectManager
        private set

    lateinit var appHomeDir: File
        private set

    lateinit var kotlincHomeDir: File
        private set

    lateinit var androidJarFile: File
        private set

    private val _isEnvironmentReady = MutableStateFlow(false)
    val isEnvironmentReady: StateFlow<Boolean> = _isEnvironmentReady.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        instance = this

        val baseDir = getExternalFilesDir(null) ?: filesDir
        appHomeDir = File(baseDir, "minimalide").apply { mkdirs() }
        kotlincHomeDir = File(appHomeDir, "kotlinc-home")
        androidJarFile = File(appHomeDir, "android.jar")

        val projectsDir = File(appHomeDir, "projects").apply { mkdirs() }
        val recentStore = RecentProjectsStore(File(appHomeDir, "recent-projects.json"))
        projectManager = ProjectManager(projectsDir, recentStore)

        applicationScope.launch {
            bootstrapEnvironment()
            _isEnvironmentReady.value = true
        }
    }

    private fun bootstrapEnvironment() {
        // 1. Extract android.jar (SDK platform classes + resources.arsc)
        if (!androidJarFile.exists() || androidJarFile.length() == 0L) {
            extractAssetToFile("android.jar", androidJarFile)
        }

        // 2. Extract core-lambda-stubs.jar
        val lambdaStubs = File(appHomeDir, "core-lambda-stubs.jar")
        if (!lambdaStubs.exists()) {
            extractAssetToFile("core-lambda-stubs.jar", lambdaStubs)
        }

        // 3. Extract default debug.keystore
        val debugKeystore = File(appHomeDir, "debug.keystore")
        if (!debugKeystore.exists()) {
            extractAssetToFile("debug.keystore", debugKeystore)
        }

        // 4. Extract kotlinc-resources.zip to kotlinc-home & set system property
        val markerFile = File(kotlincHomeDir, ".extracted-marker")
        if (!markerFile.exists()) {
            val tmpZip = File(appHomeDir, "kotlinc-resources.tmp.zip")
            if (extractAssetToFile("kotlinc-resources.zip", tmpZip)) {
                unzip(tmpZip, kotlincHomeDir)
                tmpZip.delete()
                markerFile.writeText("ok")
            }
        }
        System.setProperty("kotlinc.art.home", kotlincHomeDir.absolutePath)

        // 5. Extract pre-dexed kotlin-stdlib
        val predexDir = File(appHomeDir, "predexed").apply { mkdirs() }
        val stdlibDexZip = File(predexDir, "kotlin-stdlib.dex.zip")
        if (!stdlibDexZip.exists()) {
            extractAssetToFile("predexed/kotlin-stdlib.dex.zip", stdlibDexZip)
        }
    }

    private fun extractAssetToFile(assetPath: String, destFile: File): Boolean {
        return runCatching {
            assets.open(assetPath).use { input ->
                destFile.parentFile?.mkdirs()
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            true
        }.getOrDefault(false)
    }

    private fun unzip(zipFile: File, destDir: File) {
        destDir.mkdirs()
        ZipFile(zipFile).use { zip ->
            for (entry in zip.entries()) {
                val outFile = File(destDir, entry.name)
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    zip.getInputStream(entry).use { input ->
                        FileOutputStream(outFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
        }
    }

    companion object {
        lateinit var instance: MinimalIdeApplication
            private set

        fun get(context: Context): MinimalIdeApplication =
            context.applicationContext as MinimalIdeApplication
    }
}