pluginManagement {
    includeBuild("build-logic")
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
        maven("https://maven-central.storage-download.googleapis.com/maven2")
    }
}

buildscript {
    repositories {
        mavenCentral()
    }
    dependencies {
        classpath("org.ow2.asm:asm:9.9.1")
        classpath("org.ow2.asm:asm-commons:9.9.1")
        classpath("org.ow2.asm:asm-tree:9.9.1")
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("com.android.settings") version "9.2.1"
}

rootProject.name = "MinimalAndroidIDE"

android {
    execution {
        profiles {
            create("isolatedR8") {
                r8 {
                    runInSeparateProcess = true
                    jvmOptions += listOf(
                        "-Xmx9g",
                        "-Dcom.android.tools.r8.disableHorizontalClassMerging=true",
                    )
                }
            }
        }
        defaultProfile = "isolatedR8"
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        maven("https://redirector.kotlinlang.org/maven/kotlin-ide-plugin-dependencies") {
            content { includeGroup("org.jetbrains.kotlin") }
        }
        maven("https://packages.jetbrains.team/maven/p/ij/intellij-dependencies") {
            content {
                includeGroupByRegex("org\\.jetbrains\\.intellij.*")
                includeGroup("org.jetbrains.kotlin")
                includeModule("org.jetbrains.kotlinx", "kotlinx-coroutines-core-jvm")
            }
        }
        maven("https://cache-redirector.jetbrains.com/intellij-repository/releases") {
            content {
                includeGroupByRegex("com\\.jetbrains\\.intellij.*")
                includeModule("org.jetbrains.kotlinx", "kotlinx-coroutines-core-jvm")
            }
        }
    }
}

include(
    ":art-compat",
    ":kotlin-compiler-deps",
    ":ide-engine",
    ":app",
)