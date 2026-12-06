package dev.minimalide.engine.build

import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes
import java.io.File
import java.io.FileOutputStream
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream

object RClassGenerator {

    fun generateRJarFromJava(genJavaDir: File, outputJar: File) {
        outputJar.parentFile?.mkdirs()
        val rJavaFiles = genJavaDir.walkTopDown()
            .filter { it.isFile && it.name == "R.java" }
            .toList()

        JarOutputStream(FileOutputStream(outputJar)).use { jos ->
            jos.putNextEntry(JarEntry("META-INF/MANIFEST.MF"))
            jos.write("Manifest-Version: 1.0\r\n\r\n".toByteArray(Charsets.UTF_8))
            jos.closeEntry()

            for (rFile in rJavaFiles) {
                parseAndEmitRClasses(rFile, jos)
            }
        }
    }

    private fun parseAndEmitRClasses(rFile: File, jos: JarOutputStream) {
        val text = rFile.readText()
        val packageMatch = Regex("""package\s+([a-zA-Z0-9_.]+);""").find(text) ?: return
        val packageName = packageMatch.groupValues[1]
        val pkgPath = packageName.replace('.', '/')

        // 1. Emit main R class
        val mainWriter = ClassWriter(0)
        mainWriter.visit(
            Opcodes.V1_8,
            Opcodes.ACC_PUBLIC or Opcodes.ACC_FINAL or Opcodes.ACC_SUPER,
            "$pkgPath/R",
            null,
            "java/lang/Object",
            null,
        )
        mainWriter.visitEnd()
        writeJarEntry(jos, "$pkgPath/R.class", mainWriter.toByteArray())

        // 2. Parse inner classes like `public static final class string { ... }`
        val innerClassRegex = Regex("""public static final class\s+([a-zA-Z0-9_]+)\s*\{([^}]+)\}""")
        val fieldRegex = Regex("""public static (?:final )?int\s+([a-zA-Z0-9_]+)\s*=\s*(0x[0-9a-fA-F]+|\d+);""")

        for (match in innerClassRegex.findAll(text)) {
            val innerName = match.groupValues[1]
            val body = match.groupValues[2]

            val innerWriter = ClassWriter(0)
            innerWriter.visit(
                Opcodes.V1_8,
                Opcodes.ACC_PUBLIC or Opcodes.ACC_FINAL or Opcodes.ACC_SUPER,
                "$pkgPath/R\$$innerName",
                null,
                "java/lang/Object",
                null,
            )

            for (fieldMatch in fieldRegex.findAll(body)) {
                val fieldName = fieldMatch.groupValues[1]
                val rawVal = fieldMatch.groupValues[2]
                val intVal = if (rawVal.startsWith("0x", ignoreCase = true)) {
                    rawVal.substring(2).toLong(16).toInt()
                } else {
                    rawVal.toInt()
                }

                innerWriter.visitField(
                    Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC or Opcodes.ACC_FINAL,
                    fieldName,
                    "I",
                    null,
                    intVal,
                )?.visitEnd()
            }

            innerWriter.visitEnd()
            writeJarEntry(jos, "$pkgPath/R\$$innerName.class", innerWriter.toByteArray())
        }
    }

    private fun writeJarEntry(jos: JarOutputStream, path: String, bytes: ByteArray) {
        jos.putNextEntry(JarEntry(path))
        jos.write(bytes)
        jos.closeEntry()
    }
}