package dev.minimalide.engine.project

import java.io.File

data class FileNode(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val children: List<FileNode> = emptyList(),
)

object FileOperations {

    private val ignoredDirs = setOf(".gradle", ".idea", ".git", "build")

    fun buildFileTree(rootDir: File, showBuildDir: Boolean = false): FileNode {
        fun walk(dir: File): FileNode {
            val children = dir.listFiles()
                ?.filter { child ->
                    if (child.isDirectory) {
                        val name = child.name
                        name !in ignoredDirs || (showBuildDir && name == "build")
                    } else {
                        true
                    }
                }
                ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
                ?.map { child ->
                    if (child.isDirectory) walk(child)
                    else FileNode(name = child.name, path = child.absolutePath, isDirectory = false)
                }
                ?: emptyList()
            return FileNode(
                name = dir.name,
                path = dir.absolutePath,
                isDirectory = true,
                children = children,
            )
        }
        return walk(rootDir)
    }

    fun readText(file: File): String = file.readText(Charsets.UTF_8)

    fun writeText(file: File, content: String) {
        file.parentFile?.mkdirs()
        file.writeText(content, Charsets.UTF_8)
    }

    fun createFile(parentDir: File, name: String, initialContent: String = ""): File {
        val target = resolveSafe(parentDir, name)
        require(!target.exists()) { "File already exists: $name" }
        target.parentFile?.mkdirs()
        target.writeText(initialContent, Charsets.UTF_8)
        return target
    }

    fun createDirectory(parentDir: File, name: String): File {
        val target = resolveSafe(parentDir, name)
        require(!target.exists()) { "Directory already exists: $name" }
        check(target.mkdirs()) { "Failed to create directory: $name" }
        return target
    }

    fun rename(target: File, newName: String): File {
        val parent = requireNotNull(target.parentFile) { "Cannot rename root directory" }
        val dest = resolveSafe(parent, newName)
        require(!dest.exists()) { "Target already exists: $newName" }
        check(target.renameTo(dest)) { "Failed to rename ${target.name} to $newName" }
        return dest
    }

    fun delete(target: File) {
        check(target.deleteRecursively()) { "Failed to delete ${target.name}" }
    }

    private fun resolveSafe(parentDir: File, childName: String): File {
        val trimmed = childName.trim()
        require(trimmed.isNotEmpty() && !trimmed.contains('/') && !trimmed.contains('\\') && trimmed != "." && trimmed != "..") {
            "Invalid name: $childName"
        }
        val parentCanonical = parentDir.canonicalFile
        val resolved = File(parentCanonical, trimmed).canonicalFile
        require(resolved.parentFile == parentCanonical) { "Unsafe path traversal: $childName" }
        return resolved
    }
}