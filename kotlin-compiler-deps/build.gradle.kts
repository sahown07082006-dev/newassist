import org.jetbrains.org.objectweb.asm.ClassReader
import org.jetbrains.org.objectweb.asm.ClassWriter
import org.jetbrains.org.objectweb.asm.commons.ClassRemapper
import org.jetbrains.org.objectweb.asm.commons.Remapper
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-library`
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    jvmToolchain(17)
}

val kotlinForIde: String = libs.versions.kotlinForIde.get()
val intellijPlatform: String = libs.versions.intellijPlatform.get()

val platformJars: Configuration by configurations.creating { isTransitive = false }
val compilerJars: Configuration by configurations.creating { isTransitive = false }
val analysisApiJars: Configuration by configurations.creating { isTransitive = false }
val mergedSupportJars: Configuration by configurations.creating { isTransitive = false }

dependencies {
    // --- IntelliJ platform (un-relocated com.intellij.*) ---
    listOf(
        "com.jetbrains.intellij.platform:util-rt",
        "com.jetbrains.intellij.platform:util-class-loader",
        "com.jetbrains.intellij.platform:util-text-matching",
        "com.jetbrains.intellij.platform:util",
        "com.jetbrains.intellij.platform:util-base",
        "com.jetbrains.intellij.platform:util-coroutines",
        "com.jetbrains.intellij.platform:util-xml-dom",
        "com.jetbrains.intellij.platform:core",
        "com.jetbrains.intellij.platform:core-impl",
        "com.jetbrains.intellij.platform:extensions",
        "com.jetbrains.intellij.platform:diagnostic",
        "com.jetbrains.intellij.platform:diagnostic-telemetry",
        "com.jetbrains.intellij.java:java-frontback-psi",
        "com.jetbrains.intellij.java:java-frontback-psi-impl",
        "com.jetbrains.intellij.java:java-psi",
        "com.jetbrains.intellij.java:java-psi-impl",
        "com.jetbrains.intellij.xml:xml-parser",
        "com.jetbrains.intellij.xml:xml-psi",
        "com.jetbrains.intellij.xml:xml-psi-impl",
        "com.jetbrains.intellij.xml:xml-frontback-impl",
        "com.jetbrains.intellij.regexp:regexp",
        "com.jetbrains.intellij.platform:concurrency",
        "com.jetbrains.intellij.platform:indexing",
    ).forEach { platformJars("$it:$intellijPlatform") }

    // --- The `-for-ide` split compiler ---
    listOf(
        "org.jetbrains.kotlin:kotlin-compiler-common-for-ide",
        "org.jetbrains.kotlin:kotlin-compiler-fir-for-ide",
        "org.jetbrains.kotlin:kotlin-compiler-ir-for-ide",
        "org.jetbrains.kotlin:kotlin-compiler-fe10-for-ide",
        "org.jetbrains.kotlin:kotlin-compiler-cli-for-ide",
    ).forEach { compilerJars("$it:$kotlinForIde") }

    // --- The Kotlin Analysis API ---
    listOf(
        "org.jetbrains.kotlin:analysis-api-k2-for-ide",
        "org.jetbrains.kotlin:analysis-api-for-ide",
        "org.jetbrains.kotlin:low-level-api-fir-for-ide",
        "org.jetbrains.kotlin:analysis-api-platform-interface-for-ide",
        "org.jetbrains.kotlin:symbol-light-classes-for-ide",
        "org.jetbrains.kotlin:analysis-api-standalone-for-ide",
        "org.jetbrains.kotlin:analysis-api-impl-base-for-ide",
    ).forEach { analysisApiJars("$it:$kotlinForIde") }

    mergedSupportJars("one.util:streamex:0.7.2")
}

@org.gradle.api.tasks.CacheableTask
abstract class MergeUnshadedCompiler : DefaultTask() {
    @get:org.gradle.api.tasks.InputFiles
    @get:org.gradle.api.tasks.PathSensitive(org.gradle.api.tasks.PathSensitivity.NAME_ONLY)
    abstract val platformJars: ConfigurableFileCollection

    @get:org.gradle.api.tasks.InputFiles
    @get:org.gradle.api.tasks.PathSensitive(org.gradle.api.tasks.PathSensitivity.NAME_ONLY)
    abstract val compilerJars: ConfigurableFileCollection

    @get:org.gradle.api.tasks.InputFiles
    @get:org.gradle.api.tasks.PathSensitive(org.gradle.api.tasks.PathSensitivity.NAME_ONLY)
    abstract val analysisApiJars: ConfigurableFileCollection

    @get:org.gradle.api.tasks.InputFiles
    @get:org.gradle.api.tasks.PathSensitive(org.gradle.api.tasks.PathSensitivity.NAME_ONLY)
    abstract val extraJars: ConfigurableFileCollection

    @get:org.gradle.api.tasks.OutputFile
    abstract val outputJar: RegularFileProperty

    @TaskAction
    fun merge() {
        val remapper = object : Remapper() {
            override fun map(internalName: String): String =
                if (internalName == "kotlinx/coroutines/internal/intellij/IntellijCoroutines")
                    "com/intellij/util/IntelliJCoroutinesFacade" else super.map(internalName)
        }
        val out = outputJar.get().asFile
        out.parentFile.mkdirs()
        val seen = HashSet<String>()
        val services = LinkedHashMap<String, StringBuilder>()
        val inputs = platformJars.files.sortedBy { it.name } +
            compilerJars.files.sortedBy { it.name } +
            analysisApiJars.files.sortedBy { it.name } +
            extraJars.files.sortedBy { it.name }
        ZipOutputStream(out.outputStream().buffered()).use { zos ->
            zos.putNextEntry(ZipEntry("META-INF/MANIFEST.MF").apply { time = 315532800000L })
            zos.write("Manifest-Version: 1.0\r\nMulti-Release: true\r\n\r\n".toByteArray())
            zos.closeEntry()
            inputs.filter { it.isFile }.forEach { jar ->
                ZipFile(jar).use { zip ->
                    for (entry in zip.entries()) {
                        if (entry.isDirectory) continue
                        val name = entry.name
                        if (name == "META-INF/MANIFEST.MF") continue
                        if (name.startsWith("META-INF/") && (name.endsWith(".SF") || name.endsWith(".RSA") || name.endsWith(".DSA"))) continue
                        if (name.startsWith("org/apache/log4j/") || name.startsWith("org/jetbrains/annotations/")) continue
                        val data = zip.getInputStream(entry).readBytes()
                        if (name.startsWith("META-INF/services/")) {
                            services.getOrPut(name) { StringBuilder() }.append(String(data)).append('\n')
                            continue
                        }
                        if (!seen.add(name)) continue
                        val bytes = if (name.endsWith(".class")) {
                            val cw = ClassWriter(0)
                            ClassReader(data).accept(ClassRemapper(cw, remapper), 0)
                            cw.toByteArray()
                        } else data
                        zos.putNextEntry(ZipEntry(name).apply { time = 315532800000L })
                        zos.write(bytes)
                        zos.closeEntry()
                    }
                }
            }
            services.forEach { (n, sb) ->
                zos.putNextEntry(ZipEntry(n).apply { time = 315532800000L })
                zos.write(sb.toString().toByteArray())
                zos.closeEntry()
            }
        }
    }
}

val mergeUnshadedCompiler = tasks.register<MergeUnshadedCompiler>("mergeUnshadedCompiler") {
    platformJars.from(project.configurations.getByName("platformJars"))
    compilerJars.from(project.configurations.getByName("compilerJars"))
    analysisApiJars.from(project.configurations.getByName("analysisApiJars"))
    extraJars.from(files("libs/intellij-coroutines-facade.jar"))
    extraJars.from(project.configurations.getByName("mergedSupportJars"))
    outputJar.set(layout.buildDirectory.file("unshaded-compiler/kotlin-compiler-unshaded-$kotlinForIde.jar"))
}

listOf("apiElements", "runtimeElements").forEach { elements ->
    configurations.named(elements) {
        outgoing.artifacts.clear()
        outgoing.artifact(mergeUnshadedCompiler.flatMap { it.outputJar })
        outgoing.variants.removeIf { it.name == "classes" || it.name == "resources" }
    }
}

dependencies {
    api("org.jetbrains.kotlinx:kotlinx-collections-immutable-jvm:0.3.4")
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")
    api("com.google.guava:guava:33.2.0-jre")
    api("org.jetbrains.intellij.deps:asm-all:9.6.1")
    api(libs.stax2.api) { isTransitive = false }
    api(libs.aalto.xml) { isTransitive = false }
    api("com.github.ben-manes.caffeine:caffeine:2.9.3")
    api("org.jetbrains.intellij.deps.jna:jna:5.9.0.26") { isTransitive = false }
    api("org.jetbrains.intellij.deps.jna:jna-platform:5.9.0.26") { isTransitive = false }
    api(libs.trove4j)
    api("org.jetbrains.intellij.deps:log4j:1.2.17.2") { isTransitive = false }
    api("org.jetbrains.intellij.deps:jdom:2.0.6") { isTransitive = false }
    api("io.javaslang:javaslang:2.0.6")
    api("io.vavr:vavr:0.10.4")
    api("javax.inject:javax.inject:1")
    api("org.jetbrains.kotlin:kotlin-reflect:1.6.10")
    api("org.lz4:lz4-java:1.7.1") { isTransitive = false }
    api("org.jetbrains.intellij.deps.fastutil:intellij-deps-fastutil:8.5.14-jb1") { isTransitive = false }
    api("org.jetbrains:annotations:24.1.0")
    api("io.opentelemetry:opentelemetry-api:1.34.1") { isTransitive = false }
    api("io.opentelemetry:opentelemetry-context:1.34.1") { isTransitive = false }
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.10.2")
}

abstract class CompilerResourcesZip : DefaultTask() {
    @get:org.gradle.api.tasks.InputFiles abstract val inputJars: ConfigurableFileCollection
    @get:org.gradle.api.tasks.OutputFile abstract val outputZip: RegularFileProperty

    @TaskAction
    fun run() {
        val out = outputZip.get().asFile
        out.parentFile.mkdirs()
        var kept = 0
        ZipOutputStream(out.outputStream().buffered()).use { zos ->
            inputJars.files.filter { it.isFile && it.name.endsWith(".jar") }.sortedBy { it.name }.forEach { jar ->
                ZipFile(jar).use { zip ->
                    for (e in zip.entries()) {
                        if (e.isDirectory || e.name.endsWith(".class")) continue
                        zos.putNextEntry(ZipEntry(e.name).apply { time = 315532800000L })
                        zip.getInputStream(e).use { it.copyTo(zos) }
                        zos.closeEntry()
                        kept++
                    }
                }
            }
        }
        logger.lifecycle("compilerResourcesZip: kept $kept non-class resource(s) -> ${out.name}")
    }
}

val compilerResourcesZip = tasks.register<CompilerResourcesZip>("compilerResourcesZip") {
    inputJars.from(mergeUnshadedCompiler.flatMap { it.outputJar })
    outputZip.set(layout.buildDirectory.file("kotlinc-resources/kotlinc-resources.zip"))
}

val kotlincResourcesElements: Configuration by configurations.creating {
    isCanBeConsumed = true
    isCanBeResolved = false
}
artifacts.add(kotlincResourcesElements.name, compilerResourcesZip.flatMap { it.outputZip })