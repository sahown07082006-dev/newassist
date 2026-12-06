package dev.minimalide.app.installer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object ApkExporter {

    fun exportToDownloads(sourceApk: File, exportName: String): File {
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val targetFile = File(downloadsDir, if (exportName.endsWith(".apk")) exportName else "$exportName.apk")
        targetFile.parentFile?.mkdirs()

        FileInputStream(sourceApk).use { input ->
            FileOutputStream(targetFile).use { output ->
                input.copyTo(output)
            }
        }
        return targetFile
    }

    fun exportToUri(context: Context, sourceApk: File, destUri: Uri) {
        context.contentResolver.openOutputStream(destUri)?.use { output ->
            FileInputStream(sourceApk).use { input ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Could not open output stream for: $destUri")
    }

    fun shareApk(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Sharing ${apkFile.name}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share APK via").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}