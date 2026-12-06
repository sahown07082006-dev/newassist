package dev.minimalide.engine.deps

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class ExplodedAar(
    val rootDir: File,
    val classesJar: File,
    val resDir: File?,
    val manifestFile: File?,
    val assetsDir: File?,
    val rTxtFile: File?,
    val proguardRules: File?,
)

object AarExtractor {

    private const val AAR_VERSION = "v1"

    fun extract(aarFile: File, destinationDir: File): ExplodedAar {
        destinationDir.mkdirs()
        val marker = File(destinationDir, ".extracted")
        val classesJar = File(destinationDir, "classes.jar")
        val resDir = File(destinationDir, "res")
        val manifest = File(destinationDir, "AndroidManifest.xml")
        val assetsDir = File(destinationDir, "assets")
        val rTxt = File(destinationDir, "R.txt")
        val proguard = File(destinationDir, "proguard.txt")

        if (marker.exists() && marker.readText().trim() == AAR_VERSION && classesJar.exists()) {
            return ExplodedAar(
                rootDir = destinationDir,
                classesJar = classesJar,
                resDir = resDir.takeIf { it.isDirectory },
                manifestFile = manifest.takeIf { it.isFile },
                assetsDir = assetsDir.takeIf { it.isDirectory },
                rTxtFile = rTxt.takeIf { it.isFile },
                proguardRules = proguard.takeIf { it.isFile },
            )
        }

        destinationDir.deleteRecursively()
        destinationDir.mkdirs()

        val libJars = mutableListOf<File>()
        val scratchLibs = File(destinationDir, ".libs-scratch").apply { mkdirs() }
        var foundClassesJar = false

        ZipFile(aarFile).use { zip ->
            for (entry in zip.entries()) {
                if (entry.isDirectory) continue
                val name = entry.name
                when {
                    name == "classes.jar" -> {
                        zip.getInputStream(entry).use { input ->
                            classesJar.outputStream().use { input.copyTo(it) }
                        }
                        foundClassesJar = true
                    }
                    name.startsWith("libs/") && name.endsWith(".jar") -> {
                        val libFile = File(scratchLibs, "${libJars.size}.jar")
                        zip.getInputStream(entry).use { input ->
                            libFile.outputStream().use { input.copyTo(it) }
                        }
                        libJars.add(libFile)
                    }
                    name.startsWith("res/") || name.startsWith("assets/") ||
                        name == "AndroidManifest.xml" || name == "R.txt" || name == "proguard.txt" -> {
                        val dest = File(destinationDir, name)
                        dest.parentFile?.mkdirs()
                        zip.getInputStream(entry).use { input ->
                            dest.outputStream().use { input.copyTo(it) }
                        }
                    }
                }
            }
        }

        if (!foundClassesJar || classesJar.length() == 0L) {
            writeEmptyManifestJar(classesJar)
        }

        if (libJars.isNotEmpty()) {
            mergeLibJars(classesJar, libJars)
            scratchLibs.deleteRecursively()
        }

        marker.writeText(AAR_VERSION)

        return ExplodedAar(
            rootDir = destinationDir,
            classesJar = classesJar,
            resDir = resDir.takeIf { it.isDirectory },
            manifestFile = manifest.takeIf { it.isFile },
            assetsDir = assetsDir.takeIf { it.isDirectory },
            rTxtFile = rTxt.takeIf { it.isFile },
            proguardRules = proguard.takeIf { it.isFile },
        )
    }

    private fun mergeLibJars(mainJar: File, libs: List<File>) {
        val mergedFile = File(mainJar.parentFile, "classes.jar.merging")
        val seen = HashSet<String>()
        val allJars = listOf(mainJar) + libs

        ZipOutputStream(FileOutputStream(mergedFile).buffered()).use { out ->
            for (jar in allJars) {
                if (!jar.exists()) continue
                runCatching {
                    ZipFile(jar).use { zf ->
                        for (entry in zf.entries()) {
                            if (entry.isDirectory || !seen.add(entry.name)) continue
                            out.putNextEntry(ZipEntry(entry.name).apply { time = 0L })
                            zf.getInputStream(entry).use { it.copyTo(out) }
                            out.closeEntry()
                        }
                    }
                }
            }
        }
        if (mergedFile.exists()) {
            mainJar.delete()
            mergedFile.renameTo(mainJar)
        }
    }

    private fun writeEmptyManifestJar(jar: File) {
        ZipOutputStream(FileOutputStream(jar)).use { zos ->
            zos.putNextEntry(ZipEntry("META-INF/MANIFEST.MF"))
            zos.write("Manifest-Version: 1.0\r\n\r\n".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
    }
}
