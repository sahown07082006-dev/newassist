package dev.minimalide.engine.lang.java

import dev.minimalide.engine.build.BuildDiagnostic
import dev.minimalide.engine.build.BuildSeverity
import org.eclipse.jdt.core.compiler.CategorizedProblem
import org.eclipse.jdt.internal.compiler.CompilationResult
import org.eclipse.jdt.internal.compiler.Compiler
import org.eclipse.jdt.internal.compiler.DefaultErrorHandlingPolicies
import org.eclipse.jdt.internal.compiler.ICompilerRequestor
import org.eclipse.jdt.internal.compiler.batch.CompilationUnit
import org.eclipse.jdt.internal.compiler.batch.Main
import org.eclipse.jdt.internal.compiler.classfmt.ClassFileConstants
import org.eclipse.jdt.internal.compiler.classfmt.ClassFileReader
import org.eclipse.jdt.internal.compiler.env.INameEnvironment
import org.eclipse.jdt.internal.compiler.env.NameEnvironmentAnswer
import org.eclipse.jdt.internal.compiler.impl.CompilerOptions
import org.eclipse.jdt.internal.compiler.problem.DefaultProblemFactory
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.stream.Collectors
import java.util.zip.ZipFile

object JdtCompilerRunner {

    data class Result(
        val isSuccess: Boolean,
        val messages: List<String>,
        val diagnostics: List<BuildDiagnostic>,
    )

    private val isAndroidRuntime: Boolean =
        System.getProperty("java.vm.name").orEmpty().contains("Dalvik", ignoreCase = true) ||
            System.getProperty("java.vendor").orEmpty().contains("Android", ignoreCase = true)

    fun compile(
        sources: List<Path>,
        classpath: List<Path>,
        outputDir: Path,
        sourceLevel: String = "17",
        bootClasspath: List<Path> = emptyList(),
    ): Result {
        Files.createDirectories(outputDir)
        if (sources.isEmpty()) return Result(true, emptyList(), emptyList())

        val boot = bootClasspath.ifEmpty { if (isAndroidRuntime) classpath else emptyList() }
        val levelNum = sourceLevel.removePrefix("1.").takeWhile { it.isDigit() }.toIntOrNull() ?: 17
        if (boot.isNotEmpty() && levelNum >= 9) {
            return compileImageFree(sources, boot + classpath, outputDir, levelNum)
        }

        val args = ArrayList<String>()
        args += listOf("-source", sourceLevel, "-target", sourceLevel, "-proc:none", "-nowarn", "-g", "-d", outputDir.toString())
        if (boot.isNotEmpty()) {
            args += "-bootclasspath"
            args += boot.joinToString(File.pathSeparator) { it.toString() }
        }
        if (classpath.isNotEmpty()) {
            args += "-classpath"
            args += classpath.joinToString(File.pathSeparator) { it.toString() }
        }
        sources.forEach { args += it.toString() }

        val out = StringWriter()
        val err = StringWriter()
        val diagnostics = ArrayList<BuildDiagnostic>()
        val main = object : Main(PrintWriter(out), PrintWriter(err), false) {
            override fun getBatchRequestor(): ICompilerRequestor {
                val delegate = super.getBatchRequestor()
                return ICompilerRequestor { result ->
                    result?.allProblems?.forEach { p ->
                        if (p != null) diagnostics.add(toDiagnostic(p, result))
                    }
                    delegate.acceptResult(result)
                }
            }
        }
        val ok = runCatching { main.compile(args.toTypedArray()) }.getOrDefault(false)
        val messages = (err.toString() + "\n" + out.toString()).lines().filter { it.isNotBlank() }
        return Result(ok, messages, diagnostics)
    }

    private fun compileImageFree(
        sources: List<Path>,
        libraries: List<Path>,
        outputDir: Path,
        levelNum: Int,
    ): Result {
        val jars = libraries.filter { Files.isRegularFile(it) }.mapNotNull { runCatching { ZipFile(it.toFile()) }.getOrNull() }
        val dirs = libraries.filter { Files.isDirectory(it) }
        try {
            val packages = HashSet<String>()
            val addPackages = { binaryName: String ->
                val slash = binaryName.lastIndexOf('/')
                if (slash > 0) {
                    val pkg = binaryName.substring(0, slash)
                    var i = pkg.indexOf('/')
                    while (i >= 0) { packages.add(pkg.substring(0, i)); i = pkg.indexOf('/', i + 1) }
                    packages.add(pkg)
                }
            }
            for (z in jars) {
                val e = z.entries()
                while (e.hasMoreElements()) {
                    val n = e.nextElement().name
                    if (n.endsWith(".class")) addPackages(n)
                }
            }
            for (d in dirs) {
                Files.walk(d).use { s ->
                    s.filter { Files.isRegularFile(it) && it.toString().endsWith(".class") }
                        .collect(Collectors.toList())
                }.forEach { addPackages(d.relativize(it).toString().replace('\\', '/')) }
            }

            val env = object : INameEnvironment {
                override fun findType(compoundTypeName: Array<CharArray>): NameEnvironmentAnswer? = find(join(compoundTypeName))
                override fun findType(typeName: CharArray, packageName: Array<CharArray>): NameEnvironmentAnswer? =
                    find(if (packageName.isEmpty()) String(typeName) else join(packageName) + "/" + String(typeName))

                override fun isPackage(parentPackageName: Array<CharArray>?, packageName: CharArray): Boolean {
                    val parent = parentPackageName ?: emptyArray()
                    val pkg = if (parent.isEmpty()) String(packageName) else join(parent) + "/" + String(packageName)
                    return packages.contains(pkg)
                }

                override fun cleanup() {}

                private fun find(binarySlash: String): NameEnvironmentAnswer? {
                    val entryName = "$binarySlash.class"
                    for (d in dirs) {
                        val f = d.resolve(entryName)
                        if (!Files.isRegularFile(f)) continue
                        val bytes = runCatching { Files.readAllBytes(f) }.getOrNull() ?: continue
                        val reader = runCatching { ClassFileReader.read(bytes, entryName) }.getOrNull() ?: continue
                        return NameEnvironmentAnswer(reader, null)
                    }
                    for (z in jars) {
                        val e = z.getEntry(entryName) ?: continue
                        val bytes = runCatching { z.getInputStream(e).use { it.readBytes() } }.getOrNull() ?: continue
                        val reader = runCatching { ClassFileReader.read(bytes, entryName) }.getOrNull() ?: continue
                        return NameEnvironmentAnswer(reader, null)
                    }
                    return null
                }

                private fun join(parts: Array<CharArray>) = parts.joinToString("/") { String(it) }
            }

            val level = when (levelNum) {
                8 -> ClassFileConstants.JDK1_8
                9 -> ClassFileConstants.JDK9
                11 -> ClassFileConstants.JDK11
                17 -> ClassFileConstants.JDK17
                21 -> ClassFileConstants.JDK21
                else -> ClassFileConstants.JDK17
            }
            val options = CompilerOptions().apply {
                complianceLevel = level
                sourceLevel = level
                targetJDK = level
                produceDebugAttributes = ClassFileConstants.ATTR_SOURCE or ClassFileConstants.ATTR_LINES or ClassFileConstants.ATTR_VARS
            }

            val messages = ArrayList<String>()
            val diagnostics = ArrayList<BuildDiagnostic>()
            var hadError = false
            val requestor = ICompilerRequestor { result ->
                result.allProblems?.forEach { p ->
                    if (p.isError) {
                        hadError = true
                        val d = toDiagnostic(p, result)
                        messages.add("${d.file?.path ?: ""}:${d.line}: error: ${d.message}")
                        diagnostics.add(d)
                    }
                }
                if (!result.hasErrors()) {
                    for (cf in result.classFiles) {
                        val dst = outputDir.resolve(String(cf.fileName()) + ".class")
                        runCatching {
                            Files.createDirectories(dst.parent)
                            Files.write(dst, cf.bytes)
                        }.onFailure { hadError = true; messages.add("write failed $dst: ${it.message}") }
                    }
                }
            }

            val units = sources.filter { Files.isRegularFile(it) }.map { p ->
                CompilationUnit(String(Files.readAllBytes(p), Charsets.UTF_8).toCharArray(), p.toString(), "UTF-8")
            }
            val compiler = Compiler(
                env,
                DefaultErrorHandlingPolicies.proceedWithAllProblems(),
                options,
                requestor,
                DefaultProblemFactory(Locale.getDefault()),
            )
            return try {
                compiler.compile(units.toTypedArray())
                Result(!hadError, messages, diagnostics)
            } catch (t: Throwable) {
                val msg = "ECJ internal compile failed: ${t.message}"
                Result(false, messages + msg, diagnostics + BuildDiagnostic(BuildSeverity.ERROR, msg, "ecj"))
            }
        } finally {
            jars.forEach { runCatching { it.close() } }
        }
    }

    private fun toDiagnostic(p: CategorizedProblem, result: CompilationResult?): BuildDiagnostic {
        val file = runCatching { File(String(p.originatingFileName)) }.getOrNull()
        val line = p.sourceLineNumber.takeIf { it > 0 } ?: -1
        val seps = result?.lineSeparatorPositions
        val col = if (seps != null && line > 1 && line - 2 in seps.indices) {
            (p.sourceStart - seps[line - 2]).coerceAtLeast(1)
        } else if (line == 1) {
            p.sourceStart + 1
        } else -1
        return BuildDiagnostic(
            severity = if (p.isError) BuildSeverity.ERROR else BuildSeverity.WARNING,
            message = p.message,
            sourceTool = "ecj",
            file = file,
            line = line,
            column = col,
        )
    }
}