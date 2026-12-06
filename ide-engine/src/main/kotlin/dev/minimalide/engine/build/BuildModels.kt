package dev.minimalide.engine.build

import java.io.File

enum class BuildSeverity {
    INFO,
    WARNING,
    ERROR,
}

data class BuildDiagnostic(
    val severity: BuildSeverity,
    val message: String,
    val sourceTool: String,
    val file: File? = null,
    val line: Int = -1,
    val column: Int = -1,
)

enum class BuildStep(val label: String) {
    INITIALIZING("Preparing environment"),
    MERGING_RESOURCES("Merging resources & manifests"),
    AAPT2_COMPILE("Compiling resources (AAPT2)"),
    AAPT2_LINK("Linking resources & generating R.java"),
    GENERATING_R_JAR("Generating R bytecode jar"),
    COMPILING_KOTLIN("Compiling Kotlin sources (K2)"),
    COMPILING_JAVA("Compiling Java sources (ECJ)"),
    D8_DEXING("Dexing bytecode to classes.dex (D8)"),
    PACKAGING_APK("Packaging APK archive"),
    SIGNING_APK("Signing APK (Apksig)"),
    COMPLETED("Build successful"),
    FAILED("Build failed"),
}

data class BuildResult(
    val isSuccess: Boolean,
    val apkFile: File? = null,
    val diagnostics: List<BuildDiagnostic> = emptyList(),
    val logOutput: List<String> = emptyList(),
    val durationMillis: Long = 0L,
)