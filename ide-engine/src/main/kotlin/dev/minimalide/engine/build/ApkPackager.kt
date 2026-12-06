package dev.minimalide.engine.build

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

object ApkPackager {

    private val NO_COMPRESS_EXTENSIONS = setOf(
        "png", "jpg", "jpeg", "webp", "gif",
        "mp3", "ogg", "wav", "mp4", "m4a",
        "arsc", "dex"
    )

    fun packageApk(
        resourcesAp: File,
        dexDir: File,
        assetsDirs: List<File>,
        outputApk: File,
    ) {
        outputApk.parentFile?.mkdirs()
        if (outputApk.exists()) outputApk.delete()

        val writtenEntries = HashSet<String>()

        ZipOutputStream(FileOutputStream(outputApk).buffered()).use { zos ->
            // 1. Copy resources from resources.ap_ (resources.arsc, AndroidManifest.xml, res/*)
            if (resourcesAp.exists()) {
                ZipFile(resourcesAp).use { zf ->
                    for (entry in zf.entries()) {
                        if (entry.isDirectory) continue
                        if (!writtenEntries.add(entry.name)) continue

                        val newEntry = ZipEntry(entry.name).apply {
                            time = 315532800000L // Fixed reproducible timestamp
                        }
                        configureCompression(newEntry, entry.name)

                        zos.putNextEntry(newEntry)
                        zf.getInputStream(entry).use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }

            // 2. Add classes*.dex from dex directory
            if (dexDir.exists() && dexDir.isDirectory) {
                val dexFiles = dexDir.walkTopDown()
                    .filter { it.isFile && it.extension == "dex" }
                    .sortedBy { it.name }
                    .toList()

                var dexIndex = 1
                for (dexFile in dexFiles) {
                    val entryName = if (dexIndex == 1) "classes.dex" else "classes$dexIndex.dex"
                    if (writtenEntries.add(entryName)) {
                        val entry = ZipEntry(entryName).apply {
                            time = 315532800000L
                        }
                        configureCompression(entry, entryName)

                        zos.putNextEntry(entry)
                        dexFile.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                        dexIndex++
                    }
                }
            }

            // 3. Add project assets
            for (assetDir in assetsDirs.filter { it.isDirectory }) {
                assetDir.walkTopDown().filter { it.isFile }.forEach { file ->
                    val relPath = "assets/" + file.relativeTo(assetDir).path.replace('\\', '/')
                    if (writtenEntries.add(relPath)) {
                        val entry = ZipEntry(relPath).apply {
                            time = 315532800000L
                        }
                        configureCompression(entry, relPath)

                        zos.putNextEntry(entry)
                        file.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }
        }
    }

    private fun configureCompression(entry: ZipEntry, name: String) {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext in NO_COMPRESS_EXTENSIONS) {
            entry.method = ZipEntry.DEFLATED
        } else {
            entry.method = ZipEntry.DEFLATED
        }
    }
}