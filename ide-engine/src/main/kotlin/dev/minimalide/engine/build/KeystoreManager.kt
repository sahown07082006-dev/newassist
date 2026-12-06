package dev.minimalide.engine.build

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Date

object KeystoreManager {

    fun createReleaseKeystore(
        destFile: File,
        alias: String,
        password: String,
        commonName: String = "Android Developer",
        validityYears: Int = 30,
    ): File {
        destFile.parentFile?.mkdirs()
        if (destFile.exists()) destFile.delete()

        // 1. Generate 2048-bit RSA KeyPair
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        val keyPair = kpg.generateKeyPair()

        // 2. Self-sign X.509 Certificate using BouncyCastle
        val now = System.currentTimeMillis()
        val notBefore = Date(now - 24 * 60 * 60 * 1000L)
        val notAfter = Date(now + validityYears * 365L * 24 * 60 * 60 * 1000L)
        val serial = BigInteger(64, SecureRandom())
        val subject = X500Name("CN=$commonName, O=MinimalIDE, C=US")

        val certBuilder = JcaX509v3CertificateBuilder(
            subject,
            serial,
            notBefore,
            notAfter,
            subject,
            keyPair.public,
        )

        val signer = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
        val certHolder = certBuilder.build(signer)
        val cert = JcaX509CertificateConverter().getCertificate(certHolder)

        // 3. Store in PKCS12 format
        val keyStore = KeyStore.getInstance("PKCS12")
        keyStore.load(null, null)
        keyStore.setKeyEntry(alias, keyPair.private, password.toCharArray(), arrayOf(cert))

        FileOutputStream(destFile).use { fos ->
            keyStore.store(fos, password.toCharArray())
        }
        return destFile
    }
}