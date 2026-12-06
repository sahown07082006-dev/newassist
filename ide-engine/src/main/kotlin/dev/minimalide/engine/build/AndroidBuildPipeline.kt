package dev.minimalide.engine.build

import dev.minimalide.engine.deps.MavenResolver
import dev.minimalide.engine.deps.ResolvedArtifact
import dev.minimalide.engine.lang.java.JdtCompilerRunner
import dev.minimalide.engine.lang.kotlin.KotlinCompilerRunner
import dev.minimalide.engine.model.ProjectConfig
import java.io.File
import java.util.zip.ZipFile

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
        val lambdaStubs = File(appHomeDir, "core-lambda-stubs.jar")
        val kotlinStdlibJar = File(appHomeDir, "kotlin-stdlib.jar")
        val stdlibDexZip = File(appHomeDir, "predexed/kotlin-stdlib.dex.zip")
        val depsCacheDir = File(appHomeDir, "cache/deps").apply { mkdirs() }

        val mergedResDir = File(intermediates, "merged-res")
        val compiledResDir = File(intermediates, "compiled-res")
        val mergedManifestFile = File(intermediates, "merged-manifest/AndroidManifest.xml")
        val genJavaDir = File(intermediates, "gen")
        val rJarFile = File(intermediates, "R.jar")
        val packagedResApk = File(intermediates, "resources.ap_")
        val classesOutputDir = File(intermediates, "classes").apply {
            deleteRecursively()
            mkdirs()
        }
        val dexOutputDir = File(intermediates, "dex").apply {
            deleteRecursively()
            mkdirs()
        }
        val unsignedApk = File(outputsDir, "${project.name}-unsigned.apk")
        val signedApk = File(outputsDir, "${project.name}-debug.apk")

        val diagnostics = mutableListOf<BuildDiagnostic>()
        val fullLogs = mutableListOf<String>()

        fun log(msg: String) {
            fullLogs.add(msg)
            onLogEmitted(msg)
        }

        // STEP 0: Resolve Dependencies
        val resolvedDeps = if (project.dependencies.isNotEmpty()) {
            onStepChanged(BuildStep.INITIALIZING)
            log("Resolving ${project.dependencies.size} dependencies...")
            val resolver = MavenResolver(depsCacheDir) { log(it) }
            resolver.resolve(project.dependencies)
        } else emptyList()

        // STEP 1: Merge Resources & Manifest
        onStepChanged(BuildStep.MERGING_RESOURCES)
        log("Merging resources & manifest...")
        val rawResDirs = listOf(File(projectDir, "app/src/main/res")) +
            resolvedDeps.mapNotNull { it.explodedAar?.resDir }
        ResourceMerger.merge(rawResDirs, mergedResDir)

        val rawManifestFile = File(projectDir, "app/src/main/AndroidManifest.xml")
        val depManifests = resolvedDeps.mapNotNull { it.explodedAar?.manifestFile?.toPath() }
        val manifestForAapt = if (rawManifestFile.exists()) {
            val mergeResult = ManifestMerger.merge(
                primary = rawManifestFile.toPath(),
                libraries = depManifests,
                placeholders = mapOf("applicationId" to project.packageName),
                appMinSdk = project.minSdk,
            )
            mergeResult.messages.forEach { msg ->
                log("[manifest ${msg.severity.name.lowercase()}] ${msg.text}")
            }
            if (mergeResult.hasErrors) {
                onStepChanged(BuildStep.FAILED)
                return BuildResult(false, null, diagnostics, fullLogs)
            }
            mergedManifestFile.parentFile?.mkdirs()
            mergedManifestFile.writeText(mergeResult.xml)
            mergedManifestFile
        } else {
            rawManifestFile
        }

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
        val compiledArchives = compiledResDir.listFiles()?.filter {
            it.extension == "flat" || it.extension == "zip"
        } ?: emptyList()

        val linkResult = aapt2Runner.link(
            compiledResArchives = compiledArchives,
            manifestFile = manifestForAapt,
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

        // STEP 4: Generate R.jar
        onStepChanged(BuildStep.GENERATING_R_JAR)
        log("Emitting R bytecode jar...")
        RClassGenerator.generateRJarFromJava(genJavaDir, rJarFile)

        // Collect Java & Kotlin sources
        val javaSrcDir = File(projectDir, "app/src/main/java")
        val kotlinSrcDir = File(projectDir, "app/src/main/kotlin")
        val sourceRoots = listOf(javaSrcDir, kotlinSrcDir).filter { it.isDirectory }
        val allFiles = sourceRoots.flatMap { root ->
            root.walkTopDown().filter { it.isFile }.toList()
        }
        val kotlinSources = allFiles.filter { it.extension == "kt" }.map { it.toPath() }
        val javaSources = allFiles.filter { it.extension == "java" }.map { it.toPath() }

        val bootClasspath = listOf(androidJar, lambdaStubs).filter { it.exists() }.map { it.toPath() }
        val depJars = resolvedDeps.map { it.classesJar.toPath() }
        val baseClasspath = buildList {
            if (rJarFile.exists()) add(rJarFile.toPath())
            if (kotlinStdlibJar.exists()) add(kotlinStdlibJar.toPath())
            addAll(depJars)
        }

        // STEP 5A: Compile Kotlin
        if (kotlinSources.isNotEmpty()) {
            onStepChanged(BuildStep.COMPILING_KOTLIN)
            log("Compiling ${kotlinSources.size} Kotlin file(s)...")
            val ktResult = KotlinCompilerRunner.compile(
                kotlinSources = kotlinSources,
                javaSources = javaSources,
                classpath = baseClasspath,
                outputDir = classesOutputDir.toPath(),
                jvmTarget = "17",
                bootClasspath = bootClasspath,
            )
            ktResult.messages.forEach { log(it) }
            diagnostics.addAll(ktResult.diagnostics)
            if (!ktResult.isSuccess) {
                onStepChanged(BuildStep.FAILED)
                return BuildResult(false, null, diagnostics, fullLogs)
            }
        }

        // STEP 5B: Compile Java
        if (javaSources.isNotEmpty()) {
            onStepChanged(BuildStep.COMPILING_JAVA)
            log("Compiling ${javaSources.size} Java file(s)...")
            val javaClasspath = listOf(classesOutputDir.toPath()) + baseClasspath
            val javaResult = JdtCompilerRunner.compile(
                sources = javaSources,
                classpath = javaClasspath,
                outputDir = classesOutputDir.toPath(),
                sourceLevel = "17",
                bootClasspath = bootClasspath,
            )
            javaResult.messages.forEach { log(it) }
            diagnostics.addAll(javaResult.diagnostics)
            if (!javaResult.isSuccess) {
                onStepChanged(BuildStep.FAILED)
                return BuildResult(false, null, diagnostics, fullLogs)
            }
        }

        // STEP 6: D8 Dexing
        onStepChanged(BuildStep.D8_DEXING)
        log("Dexing classes, R.jar & dependencies...")
        val classFiles = classesOutputDir.walkTopDown().filter { it.isFile && it.extension == "class" }.toList()
        val dexInputs = classFiles + listOf(rJarFile).filter { it.exists() } + resolvedDeps.map { it.classesJar }
        val dexer = D8Dexer(androidJar, project.minSdk)
        val dexLogs = dexer.dex(
            classFilesAndJars = dexInputs,
            outputDexDir = dexOutputDir,
            extraClasspathJars = listOf(kotlinStdlibJar, lambdaStubs).filter { it.exists() },
        )
        dexLogs.forEach { log(it) }
        if (dexLogs.any { it.startsWith("D8 Compilation Error:") }) {
            onStepChanged(BuildStep.FAILED)
            return BuildResult(false, null, diagnostics, fullLogs)
        }

        if (kotlinSources.isNotEmpty() && stdlibDexZip.exists()) {
            appendPredexedZip(stdlibDexZip, dexOutputDir)
        }

        // STEP 7: Packaging APK
        onStepChanged(BuildStep.PACKAGING_APK)
        log("Packaging unsigned APK archive...")
        val assetsDirs = listOf(File(projectDir, "app/src/main/assets")) +
            resolvedDeps.mapNotNull { it.explodedAar?.assetsDir }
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

    private fun appendPredexedZip(zipFile: File, dexOutputDir: File) {
        var nextIndex = (dexOutputDir.listFiles { f -> f.extension == "dex" }?.size ?: 0) + 1
        ZipFile(zipFile).use { zip ->
            zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.endsWith(".dex") }
                .sortedBy { it.name }
                .forEach { entry ->
                    val targetName = if (nextIndex == 1) "classes.dex" else "classes$nextIndex.dex"
                    nextIndex++
                    val outFile = File(dexOutputDir, targetName)
                    zip.getInputStream(entry).use { input ->
                        outFile.outputStream().use { output -> input.copyTo(output) }
                    }
                }
        }
    }
}
