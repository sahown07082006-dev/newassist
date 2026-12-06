package dev.minimalide.engine.model

import java.io.File

data class SdkEnvironment(
    val appHomeDir: File,
    val androidJar: File,
    val aapt2Binary: File,
    val kotlinStdlibJar: File,
    val lambdaStubsJar: File,
    val debugKeystore: File,
    val depsCacheDir: File,
) {
    val isReady: Boolean
        get() = androidJar.exists() && aapt2Binary.exists() && aapt2Binary.canExecute()

    companion object {
        fun fromAppHome(appHomeDir: File, aapt2Binary: File): SdkEnvironment {
            return SdkEnvironment(
                appHomeDir = appHomeDir,
                androidJar = File(appHomeDir, "android.jar"),
                aapt2Binary = aapt2Binary,
                kotlinStdlibJar = File(appHomeDir, "kotlin-stdlib.jar"),
                lambdaStubsJar = File(appHomeDir, "core-lambda-stubs.jar"),
                debugKeystore = File(appHomeDir, "debug.keystore"),
                depsCacheDir = File(appHomeDir, "cache/deps").apply { mkdirs() },
            )
        }
    }
}
