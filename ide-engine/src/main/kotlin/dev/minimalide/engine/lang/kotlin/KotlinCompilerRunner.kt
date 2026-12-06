package dev.minimalide.engine.lang.kotlin

import dev.minimalide.engine.build.BuildDiagnostic
import dev.minimalide.engine.build.BuildSeverity
import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.common.arguments.K2JVMCompilerArguments
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSeverity
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSourceLocation
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler
import org.jetbrains.kotlin.config.Services
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

object KotlinCompilerRunner {

    data class Result(
        val isSuccess: Boolean,
        val messages: List<String>,
        val diagnostics: List<BuildDiagnostic>,
    )

    private val isAndroidRuntime: Boolean =
        System.getProperty("java.vm.name").orEmpty().contains("Dalvik", ignoreCase = true) ||
            System.getProperty("java.vendor").orEmpty().contains("Android", ignoreCase = true)

    fun compile(
        kotlinSources: List<Path>,
        javaSources: List<Path>,
        classpath: List<Path>,
        outputDir: Path,
        jvmTarget: String = "17",
        bootClasspath: List<Path> = emptyList(),
    ): Result {
        if (kotlinSources.isEmpty()) return Result(true, emptyList(), emptyList())

        if (System.getProperty("kotlin.environment.keepalive") == null) {
            System.setProperty("kotlin.environment.keepalive", "true")
        }
        runCatching { Files.createDirectories(outputDir) }

        val boot = bootClasspath.ifEmpty { if (isAndroidRuntime) classpath else emptyList() }
        val onArt = isAndroidRuntime || bootClasspath.isNotEmpty()
        val fullClasspath = (classpath + boot).distinct()
        val sourcePaths = (kotlinSources + javaSources).map { it.toString() }

        val args = K2JVMCompilerArguments().apply {
            freeArgs = sourcePaths
            destination = outputDir.toString()
            if (fullClasspath.isNotEmpty()) {
                this.classpath = fullClasspath.joinToString(File.pathSeparator) { it.toString() }
            }
            this.jvmTarget = if (jvmTarget == "8") "1.8" else jvmTarget
            noStdlib = true
            noReflect = true
            useFirLT = false
            if (onArt) {
                noJdk = true
            } else {
                jdkHome = System.getProperty("java.home")
            }
        }

        val messages = ArrayList<String>()
        val diagnostics = ArrayList<BuildDiagnostic>()
        var hasErrors = false

        val collector = object : MessageCollector {
            override fun clear() {
                messages.clear()
                diagnostics.clear()
                hasErrors = false
            }

            override fun hasErrors(): Boolean = hasErrors

            override fun report(severity: CompilerMessageSeverity, message: String, location: CompilerMessageSourceLocation?) {
                if (severity == CompilerMessageSeverity.OUTPUT ||
                    severity == CompilerMessageSeverity.LOGGING ||
                    severity == CompilerMessageSeverity.INFO
                ) return

                if (severity.isError) hasErrors = true
                val flat = message.lineSequence().joinToString(" ") { it.trim() }.trim()
                val diagSeverity = if (severity.isError) BuildSeverity.ERROR else BuildSeverity.WARNING
                diagnostics += BuildDiagnostic(
                    severity = diagSeverity,
                    message = flat,
                    sourceTool = "kotlinc",
                    file = location?.path?.let { File(it) },
                    line = location?.line ?: -1,
                    column = location?.column ?: -1,
                )
                val sev = if (severity.isError) "error" else "warning"
                val prefix = if (location != null && location.line >= 0) "${location.path}:${location.line}: " else ""
                messages += "$prefix$sev: $flat"
            }
        }

        val exit = runCatching { K2JVMCompiler().exec(collector, Services.EMPTY, args) }
            .getOrElse {
                val msg = "kotlinc threw: ${it.javaClass.name}: ${it.message}"
                return Result(
                    false,
                    messages + msg,
                    diagnostics + BuildDiagnostic(BuildSeverity.ERROR, msg, "kotlinc"),
                )
            }

        return Result(exit == ExitCode.OK && !hasErrors, messages, diagnostics)
    }
}