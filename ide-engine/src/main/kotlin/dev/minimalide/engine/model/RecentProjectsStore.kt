package dev.minimalide.engine.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class RecentProjectsStore(private val storeFile: File) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    @Synchronized
    fun load(): List<RecentProjectEntry> {
        if (!storeFile.exists()) return emptyList()
        return runCatching {
            val entries = json.decodeFromString<List<RecentProjectEntry>>(storeFile.readText())
            entries.filter { File(it.rootPath).isDirectory }
                .sortedByDescending { it.lastOpenedMillis }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun recordOpen(entry: RecentProjectEntry) {
        val updated = buildList {
            add(entry)
            addAll(load().filterNot { it.rootPath == entry.rootPath })
        }.take(20)
        save(updated)
    }

    @Synchronized
    fun remove(rootPath: String) {
        val updated = load().filterNot { it.rootPath == rootPath }
        save(updated)
    }

    private fun save(entries: List<RecentProjectEntry>) {
        storeFile.parentFile?.mkdirs()
        storeFile.writeText(json.encodeToString(entries))
    }
}