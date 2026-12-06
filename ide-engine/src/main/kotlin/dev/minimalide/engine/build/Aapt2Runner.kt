package dev.minimalide.engine.build

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

class Aapt2Runner(private val aapt2Binary: File) {

    init {
        require(aapt2Binary.exists() && aapt2Binary.canExecute()) {
            "AAPT2 binary not found or not executable: ${aapt2Binary.absolutePath}"
        }
    }

    data class ToolResult(val isSuccess: Boolean, val log: List<String>)

    fun compile(resDirs: List<File>, outputDir: File): ToolResult {
        outputDir.mkdirs()
        val allLogs = mutableListOf<String>()

        for (dir in resDirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            val cmd = mutableListOf(
                aapt2Binary.absolutePath,
                "compile",
                "--dir", dir.absolutePath,
                "-o", outputDir.absolutePath,
            )
            val result = executeProcess(cmd)
            allLogs.addAll(result.log)
            if (!result.isSuccess) {
                return ToolResult(isSuccess = false, log = allLogs)
            }
        }
        return ToolResult(isSuccess = true, log = allLogs)
    }

    fun link(
        compiledResArchives: List<File>,
        manifestFile: File,
        androidJar: File,
        packageName: String,
        minSdk: Int,
        targetSdk: Int,
        genJavaDir: File,
        outputApk: File,
        extraPackages: List<String> = emptyList(),
        overlayArchives: List<File> = emptyList(),
    ): ToolResult {
        genJavaDir.mkdirs()
        outputApk.parentFile?.mkdirs()

        val cmd = mutableListOf(
            aapt2Binary.absolutePath,
            "link",
            "-I", androidJar.absolutePath,
            "--manifest", manifestFile.absolutePath,
            "--java", genJavaDir.absolutePath,
            "-o", outputApk.absolutePath,
            "--auto-add-overlay",
            "--min-sdk-version", minSdk.toString(),
            "--target-sdk-version", targetSdk.toString(),
            "--custom-package", packageName,
        )

        for (pkg in extraPackages) {
            cmd.add("--extra-packages")
            cmd.add(pkg)
        }

        for (archive in compiledResArchives) {
            if (archive.exists() && archive.isFile) {
                cmd.add(archive.absolutePath)
            }
        }

        for (overlay in overlayArchives) {
            if (overlay.exists() && overlay.isFile) {
                cmd.add(overlay.absolutePath)
            }
        }

        return executeProcess(cmd)
    }

    private fun executeProcess(command: List<String>): ToolResult {
        return runCatching {
            val process = ProcessBuilder(command)
                .redirectErrorStream(true)
                .start()

            val lines = mutableListOf<String>()
            BufferedReader(InputStreamReader(process.inputStream, Charsets.UTF_8)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    lines.add(line!!)
                }
            }
            val exitCode = process.waitFor()
            ToolResult(isSuccess = exitCode == 0, log = lines)
        }.getOrElse { e ->
            ToolResult(isSuccess = false, log = listOf("Failed to execute AAPT2: ${e.message}"))
        }
    }
}