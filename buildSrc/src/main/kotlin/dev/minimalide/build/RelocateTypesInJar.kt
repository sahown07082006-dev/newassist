package dev.minimalide.build

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.util.Collections
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

@CacheableTask
abstract class RelocateTypesInJar : DefaultTask() {

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val inputJar: RegularFileProperty

    @get:OutputFile
    abstract val outputJar: RegularFileProperty

    @get:Input
    abstract val renames: MapProperty<String, String>

    @get:Input
    abstract val relocateEntryPaths: Property<Boolean>

    init {
        relocateEntryPaths.convention(false)
    }

    @TaskAction
    fun relocate() {
        val mapping = renames.get().entries.map { (k, v) ->
            require(k.isNotEmpty()) { "rename key must not be empty" }
            k.toByteArray(Charsets.US_ASCII) to v.toByteArray(Charsets.US_ASCII)
        }
        require(mapping.isNotEmpty()) { "no renames configured for $this" }

        val outFile = outputJar.get().asFile
        outFile.parentFile?.mkdirs()
        var patched = 0
        ZipFile(inputJar.get().asFile).use { zip ->
            ZipOutputStream(BufferedOutputStream(outFile.outputStream())).use { out ->
                for (e in Collections.list(zip.entries()).sortedBy { it.name }) {
                    val name = e.name
                    if (name.startsWith("META-INF/") &&
                        (name.endsWith(".SF") || name.endsWith(".RSA") || name.endsWith(".DSA"))
                    ) continue

                    val data = zip.getInputStream(e).use { it.readBytes() }
                    val bytes =
                        if (name.endsWith(".class")) relocateClass(data, mapping)?.also { patched++ } ?: data
                        else data
                    val outName = if (relocateEntryPaths.get()) renames.get().entries
                        .firstOrNull { name.startsWith(it.key) }?.let { it.value + name.removePrefix(it.key) } ?: name
                        else name
                    out.putNextEntry(ZipEntry(outName).apply { time = FIXED_TIME })
                    out.write(bytes)
                    out.closeEntry()
                }
            }
        }
        logger.lifecycle("RelocateTypesInJar: patched $patched class(es) in ${outFile.name} for ${renames.get()}")
        if (patched == 0) throw GradleException(
            "RelocateTypesInJar matched no classes for ${renames.get().keys} in ${inputJar.get().asFile.name}."
        )
    }

    private fun relocateClass(orig: ByteArray, mapping: List<Pair<ByteArray, ByteArray>>): ByteArray? {
        fun u2(off: Int) = ((orig[off].toInt() and 0xff) shl 8) or (orig[off + 1].toInt() and 0xff)
        if (orig.size < 10 || u2(0) != 0xCAFE || u2(2) != 0xBABE) return null

        val cpCount = u2(8)
        val out = ByteArrayOutputStream(orig.size + 64)
        out.write(orig, 0, 10)
        var i = 10
        var idx = 1
        var changed = false
        while (idx < cpCount) {
            when (val tag = orig[i].toInt() and 0xff) {
                CONSTANT_Utf8 -> {
                    val len = u2(i + 1)
                    val start = i + 3
                    var payload = orig.copyOfRange(start, start + len)
                    for ((old, new) in mapping) {
                        val rep = replaceBytes(payload, old, new)
                        if (rep !== payload) { payload = rep; changed = true }
                    }
                    if (payload.size > 0xFFFF) throw GradleException("Relocated UTF-8 constant exceeds 65535 bytes")
                    out.write(CONSTANT_Utf8)
                    out.write((payload.size ushr 8) and 0xff)
                    out.write(payload.size and 0xff)
                    out.write(payload)
                    i = start + len
                    idx += 1
                }
                7, 8, 16, 19, 20 -> { out.write(orig, i, 3); i += 3; idx += 1 }
                15 -> { out.write(orig, i, 4); i += 4; idx += 1 }
                3, 4, 9, 10, 11, 12, 17, 18 -> { out.write(orig, i, 5); i += 5; idx += 1 }
                5, 6 -> { out.write(orig, i, 9); i += 9; idx += 2 }
                else -> throw GradleException("Unknown constant-pool tag $tag at offset $i")
            }
        }
        out.write(orig, i, orig.size - i)
        return if (changed) out.toByteArray() else null
    }

    private fun replaceBytes(src: ByteArray, old: ByteArray, new: ByteArray): ByteArray {
        var i = indexOf(src, old, 0)
        if (i < 0) return src
        val out = ByteArrayOutputStream(src.size + 16)
        var pos = 0
        while (i >= 0) {
            out.write(src, pos, i - pos)
            out.write(new)
            pos = i + old.size
            i = indexOf(src, old, pos)
        }
        out.write(src, pos, src.size - pos)
        return out.toByteArray()
    }

    private fun indexOf(hay: ByteArray, needle: ByteArray, from: Int): Int {
        if (needle.isEmpty()) return -1
        val last = hay.size - needle.size
        var i = from
        while (i <= last) {
            var j = 0
            while (j < needle.size && hay[i + j] == needle[j]) j++
            if (j == needle.size) return i
            i++
        }
        return -1
    }

    private companion object {
        const val CONSTANT_Utf8 = 1
        const val FIXED_TIME = 315532800000L
    }
}