package dev.minimalide.engine.build

import com.android.apksig.ApkSigner
import java.io.File
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate

object ApkSignerTool {

    data class SignResult(val isSuccess: Boolean, val log: List<String>)

    fun sign(
        unsignedApk: File,
        signedApk: File,
        keystoreFile: File,
        storePassword: String,
        keyAlias: String,
        keyPassword: String,
        minSdk: Int = 26,
    ): SignResult {
        signedApk.parentFile?.mkdirs()
        if (signedApk.exists()) signedApk.delete()

        return runCatching {
            val keyStore = KeyStore.getInstance(if (keystoreFile.extension == "p12" || keystoreFile.extension == "pfx") "PKCS12" else "JKS")
            keystoreFile.inputStream().use { input ->
                keyStore.load(input, storePassword.toCharArray())
            }

            val entry = keyStore.getEntry(keyAlias, KeyStore.PasswordProtection(keyPassword.toCharArray()))
                ?: throw IllegalArgumentException("No key entry found for alias: $keyAlias")

            val privateKey = (entry as KeyStore.PrivateKeyEntry).privateKey
            val certificateChain = entry.certificateChain.map { it as X509Certificate }

            val signerConfig = ApkSigner.SignerConfig.Builder(
                "MINIMAL_IDE",
                privateKey,
                certificateChain,
            ).build()

            val builder = ApkSigner.Builder(listOf(signerConfig))
                .setInputApk(unsignedApk)
                .setOutputApk(signedApk)
                .setMinSdkVersion(minSdk)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(true)

            val signer = builder.build()
            signer.sign()

            SignResult(isSuccess = true, log = listOf("APK successfully aligned and signed: ${signedApk.name}"))
        }.getOrElse { e ->
            SignResult(isSuccess = false, log = listOf("Signing failed: ${e.message}"))
        }
    }
}