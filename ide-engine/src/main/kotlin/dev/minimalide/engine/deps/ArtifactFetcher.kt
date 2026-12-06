package dev.minimalide.engine.deps

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object ArtifactFetcher {

    private const val CONNECT_TIMEOUT = 15_000
    private const val READ_TIMEOUT = 30_000
    private const val MAX_REDIRECTS = 5

    fun fetchBytes(url: String): ByteArray? {
        val reply = request(url) { conn -> conn.inputStream.use { it.readBytes() } }
        return reply.body
    }

    fun downloadToFile(
        url: String,
        destFile: File,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): Boolean {
        destFile.parentFile?.mkdirs()
        val tempFile = File(destFile.parentFile, "${destFile.name}.part")
        val reply = request(url) { conn ->
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var readTotal = 0L
                    var sinceReport = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        readTotal += n
                        sinceReport += n
                        if (sinceReport >= 128 * 1024) {
                            onProgress(readTotal, total)
                            sinceReport = 0L
                        }
                    }
                    onProgress(readTotal, total)
                }
            }
            true
        }

        if (reply.success && tempFile.exists()) {
            if (destFile.exists()) destFile.delete()
            return tempFile.renameTo(destFile)
        } else {
            tempFile.delete()
            return false
        }
    }

    private class Reply<T>(val success: Boolean, val body: T? = null, val statusCode: Int = 0)

    private fun <T> request(urlStr: String, onOk: (HttpURLConnection) -> T): Reply<T> {
        var currentUrl = urlStr
        var redirects = 0
        while (redirects++ <= MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT
                readTimeout = READ_TIMEOUT
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "MinimalAndroidIDE/1.0")
                setRequestProperty("Accept", "*/*")
            }

            val code = runCatching { conn.responseCode }.getOrElse { return Reply(false) }
            when (code) {
                in 200..299 -> return Reply(true, onOk(conn), code)
                301, 302, 303, 307, 308 -> {
                    val location = conn.getHeaderField("Location") ?: return Reply(false, statusCode = code)
                    currentUrl = if (location.startsWith("http")) location else URL(URL(currentUrl), location).toString()
                }
                else -> return Reply(false, statusCode = code)
            }
        }
        return Reply(false)
    }
}
