package dev.minimalide.app.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object StorageAccess {

    fun createOpenDirectoryIntent(): Intent {
        return Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
            )
        }
    }

    fun takePersistablePermission(context: Context, treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
    }

    fun copyDocumentTreeToLocal(context: Context, treeUri: Uri, destDir: File) {
        val rootDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return
        copyDocRecursive(context, rootDoc, destDir)
    }

    private fun copyDocRecursive(context: Context, doc: DocumentFile, targetDir: File) {
        targetDir.mkdirs()
        for (file in doc.listFiles()) {
            val name = file.name ?: continue
            val childTarget = File(targetDir, name)
            if (file.isDirectory) {
                copyDocRecursive(context, file, childTarget)
            } else if (file.isFile) {
                context.contentResolver.openInputStream(file.uri)?.use { input ->
                    FileOutputStream(childTarget).use { output ->
                        input.copyTo(output)
                    }
                }
            }
        }
    }
}
