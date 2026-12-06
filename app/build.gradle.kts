import dev.minimalide.build.kotlinc.ArtPatchJarTask
import java.io.File
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("dev.minimalide.kotlinc-art")
}

configurations.matching {
    it.name.endsWith("CompileClasspath") || it.name.endsWith("RuntimeClasspath")
}.configureEach {
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-parcelize-runtime")
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-android-extensions-runtime")
}

configurations.configureEach {
    if (name.endsWith("RuntimeClasspath")) {
        exclude(group = "org.eclipse.jdt", module = "ecj")
        exclude(group = "org.eclipse.platform", module = "org.eclipse.core.runtime")
        exclude(group = "org.eclipse.platform", module = "org.eclipse.equinox.common")
        exclude(group = "org.jetbrains.intellij.deps.jna", module = "jna")
        exclude(group = "org.jetbrains.intellij.deps.jna", module = "jna-platform")
    }
}

// --- Asset Staging Tasks ---
val kotlinStdlibArtifact: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}
dependencies {
    kotlinStdlibArtifact(libs.kotlin.stdlib) { isTransitive = false }
}

val bundleKotlinStdlibAsset = tasks.register<Copy>("bundleKotlinStdlibAsset") {
    from(kotlinStdlibArtifact.elements.map { it.single().asFile })
    into(layout.buildDirectory.dir("kotlin-stdlib-asset"))
    rename { "kotlin-stdlib.jar" }
}

val stripAndroidJarAsset = tasks.register<Zip>("stripAndroidJarAsset") {
    archiveFileName.set("android.jar")
    destinationDirectory.set(layout.buildDirectory.dir("android-jar-asset"))
    from(provider { zipTree(layout.projectDirectory.file("src/main/sdk/android.jar")) }) {
        exclude("res/**", "assets/**", "NOTICES/**")
    }
    isReproducibleFileOrder = true
    isPreserveFileTimestamps = false
}

val kotlincCompilerResources: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}
dependencies {
    kotlincCompilerResources(project(path = ":kotlin-compiler-deps", configuration = "kotlincResourcesElements"))
}

val bundleKotlincResourcesAsset = tasks.register<Copy>("bundleKotlincResourcesAsset") {
    from(kotlincCompilerResources)
    into(layout.buildDirectory.dir("kotlinc-resources-asset"))
}

val r8DexTool: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}
dependencies { r8DexTool(libs.android.r8) { isTransitive = false } }

val predexKotlinStdlib = tasks.register<JavaExec>("predexKotlinStdlib") {
    val outZip = layout.buildDirectory.file("predexed-asset/predexed/kotlin-stdlib.dex.zip")
    classpath = r8DexTool
    mainClass.set("com.android.tools.r8.D8")
    inputs.files(kotlinStdlibArtifact).withPropertyName("jar").withNormalizer(ClasspathNormalizer::class)
    outputs.file(outZip).withPropertyName("dexZip")
    outputs.cacheIf("pure function of D8 and kotlin-stdlib") { true }
    doFirst {
        val out = outZip.get().asFile
        out.parentFile.mkdirs()
        out.delete()
        args = listOf("--debug", "--min-api", "26", "--output", out.absolutePath, kotlinStdlibArtifact.singleFile.absolutePath)
    }
}

val r8StaxRuntime: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}
dependencies {
    r8StaxRuntime(libs.stax.api)
    r8StaxRuntime(libs.aalto.xml)
    r8StaxRuntime(libs.stax2.api)
}

val patchR8ForArt = tasks.register<ArtPatchJarTask>("patchR8ForArt") {
    dependsOn(":ide-engine:compileJava")
    inputJar.from(r8DexTool)
    shims.from(
        project(":ide-engine").layout.buildDirectory.dir("classes/java/main").map {
            fileTree(it) { include("dev/minimalide/compat/jdt/InputStreamCompat*.class") }
        },
    )
    outputJar.set(layout.buildDirectory.file("r8-art/r8-art.jar"))
}

val bundleR8DexAsset = tasks.register<JavaExec>("bundleR8DexAsset") {
    val outZip = layout.buildDirectory.file("r8-dex-asset/r8.dex.zip")
    val dexOnlyZip = layout.buildDirectory.file("r8-dex-asset/r8-dex-only.zip")
    classpath = r8DexTool
    mainClass.set("com.android.tools.r8.D8")
    inputs.files(r8DexTool).withPropertyName("r8Tool").withNormalizer(ClasspathNormalizer::class)
    val patchedR8 = patchR8ForArt.flatMap { it.outputJar }
    inputs.file(patchedR8).withPropertyName("patchedR8").withNormalizer(ClasspathNormalizer::class)
    inputs.files(r8StaxRuntime).withPropertyName("staxRuntime").withNormalizer(ClasspathNormalizer::class)
    outputs.file(outZip).withPropertyName("r8DexZip")
    outputs.cacheIf("r8.dex.zip is a pure function of pinned r8 + StAX") { true }
    doFirst {
        val dexOnly = dexOnlyZip.get().asFile
        dexOnly.parentFile.mkdirs()
        dexOnly.delete()
        args = listOf(
            "--release", "--min-api", "26", "--output", dexOnly.absolutePath,
            patchedR8.get().asFile.absolutePath,
        ) + r8StaxRuntime.files.map { it.absolutePath }
    }
    doLast {
        val dexOnly = dexOnlyZip.get().asFile
        val out = outZip.get().asFile
        out.delete()
        val written = HashSet<String>()
        ZipOutputStream(out.outputStream().buffered()).use { zos ->
            fun copyEntries(from: File, keep: (ZipEntry) -> Boolean) {
                ZipFile(from).use { zf ->
                    zf.entries().asSequence().filter { !it.isDirectory && keep(it) }.forEach { e ->
                        if (!written.add(e.name)) return@forEach
                        zos.putNextEntry(ZipEntry(e.name))
                        zf.getInputStream(e).use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }
            copyEntries(dexOnly) { it.name.endsWith(".dex") }
            copyEntries(r8DexTool.singleFile) { !it.name.endsWith(".class") && it.name != "META-INF/MANIFEST.MF" }
            r8StaxRuntime.files.forEach { jar ->
                copyEntries(jar) { it.name.startsWith("META-INF/services/javax.xml.stream.") }
            }
        }
        dexOnly.delete()
    }
}

// --- 16 KB page-aligned native aapt2 (ReVanced v1.1.0) ---
val aapt2ReleaseTag = "v1.1.0"
val aapt2Source = "revanced-$aapt2ReleaseTag"
val aapt2Abis = listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")

val fetchAndroidBuildTools = tasks.register("fetchAndroidBuildTools") {
    group = "build setup"
    val jniLibsDir = layout.projectDirectory.dir("src/main/jniLibs").asFile
    doLast {
        for (abi in aapt2Abis) {
            val abiDir = File(jniLibsDir, abi)
            val aapt2 = File(abiDir, "libaapt2.so")
            val marker = File(abiDir, ".aapt2-source")
            val upToDate = aapt2.exists() && aapt2.length() > 0L &&
                marker.takeIf { it.exists() }?.readText()?.trim() == aapt2Source
            if (upToDate) continue
            abiDir.mkdirs()
            aapt2.delete()
            val url = "https://github.com/ReVanced/aapt2/releases/download/$aapt2ReleaseTag/aapt2-$abi"
            logger.lifecycle("Fetching aapt2 ($abi) from $url")
            val tmp = File.createTempFile("aapt2-$abi", ".bin")
            try {
                URL(url).openStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
                val magic = tmp.inputStream().use { it.readNBytes(4) }
                val isElf = magic.size == 4 && magic[0] == 0x7F.toByte() &&
                    magic[1] == 'E'.code.toByte() && magic[2] == 'L'.code.toByte() && magic[3] == 'F'.code.toByte()
                if (!isElf || tmp.length() < 100_000L) {
                    throw GradleException("Downloaded aapt2 ($abi) is not a valid ELF binary")
                }
                tmp.copyTo(aapt2, overwrite = true)
                aapt2.setExecutable(true)
                marker.writeText(aapt2Source)
            } finally {
                tmp.delete()
            }
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(
        fetchAndroidBuildTools,
        stripAndroidJarAsset,
        bundleKotlinStdlibAsset,
        bundleKotlincResourcesAsset,
        bundleR8DexAsset,
        predexKotlinStdlib,
    )
}

android {
    namespace = "dev.minimalide.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.minimalide.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
    }

    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("android-jar-asset").get().asFile)
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("kotlin-stdlib-asset").get().asFile)
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("kotlinc-resources-asset").get().asFile)
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("r8-dex-asset").get().asFile)
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("predexed-asset").get().asFile)

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/*.RSA", "META-INF/*.SF", "META-INF/*.DSA",
                "META-INF/eclipse.inf", "META-INF/ECLIPSE_.*",
                "plugin.xml", "plugin.properties", "fragment.xml", "fragment.properties",
                "about.html", "about.ini", "about.properties", "about.mappings", "about_files/**",
                "systembundle.properties", "profile.list", "**/*.profile", ".api_description",
                "**/*.api_description", ".options", "OSGI-INF/**", "OSGI-OPT/**",
                "*.html", "notice.html", "epl-v10.html", "license.html",
                "META-INF/AL2.0", "META-INF/LGPL2.1", "META-INF/LICENSE", "META-INF/LICENSE.txt",
                "META-INF/LICENSE.md", "META-INF/NOTICE", "META-INF/NOTICE.txt", "META-INF/NOTICE.md",
                "META-INF/DEPENDENCIES", "META-INF/*.txt",
                "com/intellij/documentation/mdn/**",
                "com/sun/jna/aix-*/**", "com/sun/jna/darwin-*/**", "com/sun/jna/win32-*/**",
                "com/sun/jna/platform/win32/COM/tlb/imp/**",
                "org/bouncycastle/pqc/**",
            )
            pickFirsts += setOf(
                "META-INF/MANIFEST.MF",
                "**/*.kotlin_builtins",
                "**/*.kotlin_metadata",
            )
        }
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += setOf("**/libaapt2.so")
        }
        dex {
            useLegacyPackaging = false
        }
    }

    androidResources {
        noCompress += setOf("jar", "zip")
    }
}

dependencies {
    implementation(project(":ide-engine"))
    implementation(project(":art-compat"))

    implementation(libs.eclipse.contenttype) { isTransitive = false }
    implementation(libs.eclipse.jobs) { isTransitive = false }

    implementation(libs.kotlin.compose.compiler.plugin.ide) { isTransitive = false }

    implementation(libs.android.r8)
    implementation(libs.android.apksig)
    implementation(libs.bouncycastle.pkix)

    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.core)
    implementation(libs.androidx.annotation)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
}