plugins {
    id("java-library")
    id("java-gradle-plugin")
    id("org.jetbrains.kotlin.jvm") version "2.4.20"
    id("maven-publish")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    compileOnly("com.android.tools.build:gradle-api:9.2.1")
    implementation("org.ow2.asm:asm:9.9.1")
    implementation("org.ow2.asm:asm-commons:9.9.1")
    implementation("org.ow2.asm:asm-tree:9.9.1")
}

gradlePlugin {
    plugins {
        create("kotlincArt") {
            id = "dev.minimalide.kotlinc-art"
            implementationClass = "dev.minimalide.build.kotlinc.KotlincArtPlugin"
        }
    }
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
            groupId = "com.example.minimalandroidide"
            artifactId = "build-logic"
            version = "1.0.0"
        }
    }
}