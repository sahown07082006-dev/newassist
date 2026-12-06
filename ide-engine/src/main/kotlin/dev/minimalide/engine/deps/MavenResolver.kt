package dev.minimalide.engine.deps

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

data class ResolvedArtifact(
    val coordinate: String,
    val file: File,
    val explodedAar: ExplodedAar? = null,
) {
    val classesJar: File get() = explodedAar?.classesJar ?: file
}

class MavenResolver(
    private val cacheDir: File,
    private val onLog: (String) -> Unit = {},
) {
    private val repositories = listOf(
        "https://maven.google.com/",
        "https://repo1.maven.org/maven2/",
        "https://jitpack.io/",
    )

    fun resolve(coordinates: List<String>): List<ResolvedArtifact> {
        val resolved = mutableMapOf<String, ResolvedArtifact>()
        val queue = ArrayDeque(coordinates)
        val visited = HashSet<String>()

        while (queue.isNotEmpty()) {
            val coord = queue.removeFirst().trim()
            if (coord.isBlank() || !visited.add(coord)) continue

            val parts = coord.split(":")
            if (parts.size < 3) continue
            val group = parts[0]
            val name = parts[1]
            val version = parts[2]
            val key = "$group:$name"

            if (resolved.containsKey(key)) continue

            val artifact = resolveSingle(group, name, version)
            if (artifact != null) {
                resolved[key] = artifact
                val transitive = parseTransitiveDeps(group, name, version)
                queue.addAll(transitive)
            } else {
                onLog("Failed to resolve dependency: $coord")
            }
        }
        return resolved.values.toList()
    }

    private fun resolveSingle(group: String, name: String, version: String): ResolvedArtifact? {
        val relPath = "${group.replace('.', '/')}/$name/$version/$name-$version"
        val artifactDir = File(cacheDir, "${group.replace('.', '_')}/$name/$version").apply { mkdirs() }

        val aarFile = File(artifactDir, "$name-$version.aar")
        val jarFile = File(artifactDir, "$name-$version.jar")

        if (aarFile.exists()) {
            val exploded = AarExtractor.extract(aarFile, File(artifactDir, "exploded"))
            return ResolvedArtifact("$group:$name:$version", aarFile, exploded)
        }
        if (jarFile.exists()) {
            return ResolvedArtifact("$group:$name:$version", jarFile)
        }

        for (repo in repositories) {
            val aarUrl = "$repo$relPath.aar"
            onLog("Fetching $aarUrl...")
            if (ArtifactFetcher.downloadToFile(aarUrl, aarFile)) {
                val exploded = AarExtractor.extract(aarFile, File(artifactDir, "exploded"))
                return ResolvedArtifact("$group:$name:$version", aarFile, exploded)
            }

            val jarUrl = "$repo$relPath.jar"
            onLog("Fetching $jarUrl...")
            if (ArtifactFetcher.downloadToFile(jarUrl, jarFile)) {
                return ResolvedArtifact("$group:$name:$version", jarFile)
            }
        }
        return null
    }

    private fun parseTransitiveDeps(group: String, name: String, version: String): List<String> {
        val relPath = "${group.replace('.', '/')}/$name/$version/$name-$version.pom"
        for (repo in repositories) {
            val bytes = ArtifactFetcher.fetchBytes("$repo$relPath") ?: continue
            return extractDependenciesFromPom(bytes)
        }
        return emptyList()
    }

    private fun extractDependenciesFromPom(pomBytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        runCatching {
            val doc = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
            }.newDocumentBuilder().parse(ByteArrayInputStream(pomBytes))

            val depNodes = doc.getElementsByTagName("dependency")
            for (i in 0 until depNodes.length) {
                val dep = depNodes.item(i) as? Element ?: continue
                val scope = dep.getElementsByTagName("scope").item(0)?.textContent?.trim() ?: "compile"
                val optional = dep.getElementsByTagName("optional").item(0)?.textContent?.trim() == "true"
                if (optional || (scope != "compile" && scope != "runtime")) continue

                val g = dep.getElementsByTagName("groupId").item(0)?.textContent?.trim().orEmpty()
                val a = dep.getElementsByTagName("artifactId").item(0)?.textContent?.trim().orEmpty()
                val v = dep.getElementsByTagName("version").item(0)?.textContent?.trim().orEmpty()
                if (g.isNotBlank() && a.isNotBlank() && v.isNotBlank() && !v.startsWith("\${")) {
                    list.add("$g:$a:$v")
                }
            }
        }
        return list
    }
}
