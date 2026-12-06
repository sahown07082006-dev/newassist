package dev.minimalide.engine.build

import com.android.tools.r8.D8
import com.android.tools.r8.D8Command
import com.android.tools.r8.OutputMode
import java.io.File
import java.nio.file.Path

class D8Dexer(
    private val androidJar: File,
    private val minSdk: Int = 26,
) {

    fun dex(
        classFilesAndJars: List<File>,
        outputDexDir: File,
        extraClasspathJars: List<File> = emptyList(),
    ): List<String> {
        outputDexDir.mkdirs()
        val logs = mutableListOf<String>()

        val existingInputs = classFilesAndJars.filter { it.exists() }
        if (existingInputs.isEmpty()) return logs

        val commandBuilder = D8Command.builder()
            .setMinApiLevel(minSdk)
            .setMode(com.android.tools.r8.CompilationMode.DEBUG)
            .setOutput(outputDexDir.toPath(), OutputMode.DexIndexed)
            .addLibraryFiles(androidJar.toPath())

        for (input in existingInputs) {
            commandBuilder.addProgramFiles(input.toPath())
        }

        for (cp in extraClasspathJars.filter { it.exists() && it.isFile }) {
            commandBuilder.addClasspathFiles(cp.toPath())
        }

        runCatching {
            D8.run(commandBuilder.build())
        }.onFailure { e ->
            logs.add("D8 Compilation Error: ${e.message}")
        }

        return logs
    }
}