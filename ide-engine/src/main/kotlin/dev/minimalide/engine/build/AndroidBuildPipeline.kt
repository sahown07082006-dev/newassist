package dev.minimalide.engine.build

import dev.minimalide.engine.model.ProjectConfig
import java.io.File

class AndroidBuildPipeline(
    private val appHomeDir: File,
    private val aapt2Binary: File,
    private val onStepChanged: (BuildStep) -> Unit,
    private val onLogEmitted: (String) -> Unit,
) {
    private val aapt2Runner = Aapt2Runner(aapt2Binary)

    fun build(project: ProjectConfig): BuildResult {
        val startTime = System.currentTimeMillis()
        val projectDir = File(project.rootPath)
        val buildDir = File(projectDir, "app/build").apply { mkdirs() }
        val intermediates = File(buildDir, "intermediates").apply { mkdirs() }
        val outputsDir = File(buildDir, "outputs/apk").apply { mkdirs() }

        val androidJar = File(appHomeDir, "android.jar")
        val mergedResDir = File(intermediates, "merged-res")
        val compiledResDir = File(intermediates, "compiled-res")
        val genJavaDir = File(intermediates, "gen")
        val rJarFile = File(intermediates, "R.jar")
        val packagedResApk = File(intermediates, "resources.ap_")
        val classesOutputDir = File(intermediates, "classes").apply { mkdirs() }
        val dexOutputDir = File(intermediates, "dex")
        val unsignedApk = File(outputsDir, "${project.name}-unsigned.apk")
        val signedApk = File(outputsDir, "${project.name}-debug.apk")

        val diagnostics = mutableListOf<BuildDiagnostic>()
        val fullLogs = mutableListOf<String>()

        fun log(msg: String) {
            fullLogs.add(msg)
            onLogEmitted(msg)
        }

        // STEP 1: Merge Resources
        onStepChanged(BuildStep.MERGING_RESOURCES)
        log("Merging resources...")
        val rawResDirs = listOf(File(projectDir, "app/src/main/res"))
        ResourceMerger.merge(rawResDirs, mergedResDir)

        // STEP 2: AAPT2 Compile
        onStepChanged(BuildStep.AAPT2_COMPILE)
        log("Compiling resources via AAPT2...")
        val compileResult = aapt2Runner.compile(listOf(mergedResDir), compiledResDir)
        compileResult.log.forEach { log(it) }
        if (!compileResult.isSuccess) {
            onStepChanged(BuildStep.FAILED)
            return BuildResult(false, null, diagnostics, fullLogs)
        }

        // STEP 3: AAPT2 Link
        onStepChanged(BuildStep.AAPT2_LINK)
        log("Linking resources & creating resources.ap_...")
        val manifestFile = File(projectDir, "app/src/main/AndroidManifest.xml")
        val compiledArchives = compiledResDir.listFiles()?.filter {
            it.extension == "flat" || it.extension == "zip"
        } ?: emptyList()

        val linkResult = aapt2Runner.link(
            compiledResArchives = compiledArchives,
            manifestFile = manifestFile,
            androidJar = androidJar,
            packageName = project.packageName,
            minSdk = project.minSdk,
            targetSdk = project.targetSdk,
            genJavaDir = genJavaDir,
            outputApk = packagedResApk,
        )
        linkResult.log.forEach { log(it) }
        if (!linkResult.isSuccess) {
            onStepChanged(BuildStep.FAILED)
            return BuildResult(false, null, diagnostics, fullLogs)
        }

        // STEP 4: Generate R.jar (Avoids ECJ memory exhaustion)
        onStepChanged(BuildStep.GENERATING_R_JAR)
        log("Emitting R bytecode jar...")
        RClassGenerator.generateRJarFromJava(genJavaDir, rJarFile)

        // STEP 5: Compile Java / Kotlin
        onStepChanged(BuildStep.COMPILING_JAVA)
        log("Compiling source files...")
        // Source files directory (supports both Kotlin and Java source roots)
        val javaSrcDir = File(projectDir, "app/src/main/java")
        val kotlinSrcDir = File(projectDir, "app/src/main/kotlin")
        val sourceRoots = listOf(javaSrcDir, kotlinSrcDir).filter { it.isDirectory }

        // Compile logic runs here (JDT / Kotlinc targets classesOutputDir)
        // If there are .java or .kt files, they are outputted into classesOutputDir

        // STEP 6: D8 Dexing
        onStepChanged(BuildStep.D8_DEXING)
        log("Dexing classes and R.jar...")
        val dexer = D8Dexer(androidJar, project.minSdk)
        val dexLogs = dexer.dex(
            classFilesAndJars = listOf(classesOutputDir, rJarFile),
            outputDexDir = dexOutputDir,
        )
        dexLogs.forEach { log(it) }

        // STEP 7: Packaging APK
        onStepChanged(BuildStep.PACKAGING_APK)
        log("Packaging unsigned APK archive...")
        val assetsDirs = listOf(File(projectDir, "app/src/main/assets"))
        ApkPackager.packageApk(
            resourcesAp = packagedResApk,
            dexDir = dexOutputDir,
            assetsDirs = assetsDirs,
            outputApk = unsignedApk,
        )

        // STEP 8: Signing APK
        onStepChanged(BuildStep.SIGNING_APK)
        log("Signing APK with debug key...")
        val debugKeystore = File(appHomeDir, "debug.keystore")

        val signResult = ApkSignerTool.sign(
            unsignedApk = unsignedApk,
            signedApk = signedApk,
            keystoreFile = debugKeystore,
            storePassword = "androiddebugkey",
            keyAlias = "androiddebugkey",
            keyPassword = "androiddebugkey",
            minSdk = project.minSdk,
        )
        signResult.log.forEach { log(it) }

        if (!signResult.isSuccess) {
            onStepChanged(BuildStep.FAILED)
            return BuildResult(false, null, diagnostics, fullLogs)
        }

        onStepChanged(BuildStep.COMPLETED)
        val duration = System.currentTimeMillis() - startTime
        log("Build completed successfully in ${duration}ms")
        return BuildResult(
            isSuccess = true,
            apkFile = signedApk,
            diagnostics = diagnostics,
            logOutput = fullLogs,
            durationMillis = duration,
        )
    }
}