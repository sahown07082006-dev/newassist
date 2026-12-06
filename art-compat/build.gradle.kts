import dev.minimalide.build.RelocateTypesInJar
import java.io.File
import java.net.URI
import java.nio.file.FileSystems
import java.nio.file.Files
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

plugins {
    `java-library`
}

// --- ecj-on-ART patch (java.lang.Runtime$Version) ---
val ecjUnpatched: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}
dependencies { ecjUnpatched(libs.jdt.ecj) { isTransitive = false } }

val relocateEcjForArt = tasks.register<RelocateTypesInJar>("relocateEcjForArt") {
    inputJar.fileProvider(ecjUnpatched.elements.map { it.single().asFile })
    outputJar.set(layout.buildDirectory.file("ecj-art/ecj-art.jar"))
    renames.put("java/lang/Runtime\$Version", "dev/minimalide/compat/jdt/RuntimeVersion")
}

// --- Eclipse-runtime-on-ART patch (java.lang.StackWalker) ---
val eclipseRuntimeUnpatched: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}
dependencies { eclipseRuntimeUnpatched(libs.jdt.core) }

fun eclipseRuntimeJar(prefix: String) =
    eclipseRuntimeUnpatched.elements.map { set -> set.map { it.asFile }.single { it.name.startsWith(prefix) } }

val relocateCoreRuntimeForArt = tasks.register<RelocateTypesInJar>("relocateCoreRuntimeForArt") {
    inputJar.fileProvider(eclipseRuntimeJar("org.eclipse.core.runtime-"))
    outputJar.set(layout.buildDirectory.file("eclipse-art/org.eclipse.core.runtime-art.jar"))
    renames.put("java/lang/StackWalker", "dev/minimalide/compat/jdt/StackWalker")
}

val relocateEquinoxCommonForArt = tasks.register<RelocateTypesInJar>("relocateEquinoxCommonForArt") {
    inputJar.fileProvider(eclipseRuntimeJar("org.eclipse.equinox.common-"))
    outputJar.set(layout.buildDirectory.file("eclipse-art/org.eclipse.equinox.common-art.jar"))
    renames.put("java/lang/StackWalker", "dev/minimalide/compat/jdt/StackWalker")
}

// --- javax.xml.stream (StAX API) ---
val staxApi: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}
dependencies { staxApi(libs.stax.api) { isTransitive = false } }

val generateStaxApiJar = tasks.register<Jar>("generateStaxApiJar") {
    description = "Package the standalone javax.xml.stream (StAX) API as a dexable jar."
    from(staxApi.elements.map { set -> set.map { zipTree(it.asFile) } }) { include("javax/xml/stream/**") }
    archiveFileName.set("stax-api.jar")
    destinationDirectory.set(layout.buildDirectory.dir("stax-api"))
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

// --- javax.* JDK types (java.desktop, java.management) for on-device K2 ---
val javaxApiEntries = listOf(
    "java.desktop" to "javax/swing/Icon.class",
    "java.management" to "javax/management/NotificationListener.class",
    "java.management" to "javax/management/NotificationFilter.class",
    "java.management" to "javax/management/Notification.class",
)

val generateSwingApiJar = tasks.register("generateSwingApiJar") {
    description = "Extract the javax.swing/javax.management types the unshaded platform links against into a dexable jar."
    val outJar = layout.buildDirectory.file("swing-api/swing-api.jar")
    inputs.property("entries", javaxApiEntries.map { "${it.first}:${it.second}" })
    outputs.file(outJar)
    doLast {
        val out = outJar.get().asFile
        out.parentFile.mkdirs()
        val jrt = FileSystems.getFileSystem(URI.create("jrt:/"))
        ZipOutputStream(out.outputStream().buffered()).use { zos ->
            for ((module, path) in javaxApiEntries) {
                zos.putNextEntry(ZipEntry(path).apply { time = 315532800000L })
                Files.copy(jrt.getPath("/modules/$module/$path"), zos)
                zos.closeEntry()
            }
        }
        logger.lifecycle("generateSwingApiJar: wrote ${javaxApiEntries.size} javax classes -> ${out.name}")
    }
}

// --- ART shims (javax.swing.SwingUtilities, jdk.jfr.*) ---
val artShimAndroidJar = provider {
    val sdkDir = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")
        ?: rootProject.file("local.properties").takeIf { it.exists() }
            ?.let { Properties().apply { it.inputStream().use { s -> load(s) } }.getProperty("sdk.dir") }
    val sdkPlatformJar = sdkDir?.let { File(it, "platforms/android-36/android.jar") }?.takeIf { it.exists() }
    sdkPlatformJar
        ?: rootProject.file("app/src/main/sdk/android.jar").takeIf { it.exists() }
        ?: throw GradleException("Android SDK android.jar not found")
}

val compileArtShims = tasks.register<JavaCompile>("compileArtShims") {
    source = fileTree(layout.projectDirectory.dir("src/artShims/java"))
    classpath = files()
    options.bootstrapClasspath = files(artShimAndroidJar)
    sourceCompatibility = "8"
    targetCompatibility = "8"
    destinationDirectory.set(layout.buildDirectory.dir("art-shims/classes"))
}

val artShimsJar = tasks.register<Jar>("artShimsJar") {
    from(compileArtShims.flatMap { it.destinationDirectory })
    archiveFileName.set("art-shims.jar")
    destinationDirectory.set(layout.buildDirectory.dir("art-shims"))
}

// --- Merge every ART compatibility jar into the single artifact ---
val mergeCompatJars = tasks.register<Jar>("mergeCompatJars") {
    description = "Merge every ART compatibility jar into the single artifact this module publishes."
    archiveFileName.set("art-compat.jar")
    destinationDirectory.set(layout.buildDirectory.dir("art-compat"))
    duplicatesStrategy = DuplicatesStrategy.FAIL
    exclude(".api_description", ".options", "about.html", "plugin.properties")
    exclude("NOTICE", "LICENSE", "NOTICE.txt", "LICENSE.txt")
    exclude("META-INF/MANIFEST.MF", "META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA")
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true

    from(relocateEcjForArt.map { zipTree(it.outputJar) })
    from(relocateCoreRuntimeForArt.map { zipTree(it.outputJar) })
    from(relocateEquinoxCommonForArt.map { zipTree(it.outputJar) })
    from(artShimsJar.map { zipTree(it.archiveFile) })
    from(generateStaxApiJar.map { zipTree(it.archiveFile) })
    from(generateSwingApiJar.map { zipTree(it.outputs.files.singleFile) })
    from(zipTree(layout.projectDirectory.file("libs/java-compiler.jar")))
}

listOf("apiElements", "runtimeElements").forEach { elements ->
    configurations.named(elements) {
        outgoing.artifacts.clear()
        outgoing.artifact(mergeCompatJars.flatMap { it.archiveFile })
        outgoing.variants.removeIf { it.name == "classes" || it.name == "resources" }
    }
}