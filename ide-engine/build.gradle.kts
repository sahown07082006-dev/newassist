plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    `java-library`
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":kotlin-compiler-deps"))
    implementation(libs.jdt.core)
    implementation(libs.eclipse.contenttype) { isTransitive = false }
    implementation(libs.eclipse.jobs) { isTransitive = false }

    implementation(libs.kotlin.metadata.jvm)
    implementation(libs.kotlin.compose.compiler.plugin.ide) { isTransitive = false }

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.ow2.asm)

    // In-process Android build tools: compileOnly here, dexed inside :app
    compileOnly(libs.android.r8)
    compileOnly(libs.android.apksig)
    compileOnly(libs.bouncycastle.pkix)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.android.r8)
    testImplementation(libs.android.apksig)
    testImplementation(libs.bouncycastle.pkix)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    maxHeapSize = "1536m"
}