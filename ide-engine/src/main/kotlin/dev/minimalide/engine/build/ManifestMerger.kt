package dev.minimalide.engine.build

import org.w3c.dom.Attr
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory

object ManifestMerger {

    const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    const val TOOLS_NS = "http://schemas.android.com/tools"

    enum class Severity { INFO, WARNING, ERROR }
    data class Message(val severity: Severity, val text: String)
    data class Result(val xml: String, val messages: List<Message>) {
        val hasErrors: Boolean get() = messages.any { it.severity == Severity.ERROR }
    }

    fun merge(
        primary: Path,
        libraries: List<Path> = emptyList(),
        placeholders: Map<String, String> = emptyMap(),
        appMinSdk: Int? = null,
    ): Result {
        val primaryXml = Files.readAllBytes(primary).toString(Charsets.UTF_8)
        val libXmls = libraries.mapNotNull { lib ->
            runCatching { lib to Files.readAllBytes(lib).toString(Charsets.UTF_8) }.getOrNull()
        }
        return mergeXml(
            primary = primaryXml,
            libraries = libXmls.map { it.second },
            placeholders = placeholders,
            libraryNames = libXmls.map { it.first.toString() },
            appMinSdk = appMinSdk,
        )
    }

    fun mergeXml(
        primary: String,
        libraries: List<String>,
        placeholders: Map<String, String> = emptyMap(),
        libraryNames: List<String> = emptyList(),
        appMinSdk: Int? = null,
    ): Result {
        val messages = ArrayList<Message>()
        val mergedDoc = runCatching { parse(primary) }.getOrElse {
            return Result(primary, listOf(Message(Severity.ERROR, "primary manifest is not valid XML: ${it.message}")))
        }
        substitutePlaceholders(mergedDoc.documentElement, placeholders, "primary manifest", messages)

        val appUsesSdk = childElements(mergedDoc.documentElement).firstOrNull { it.tagName == "uses-sdk" }
        val effectiveAppMin = appMinSdk
            ?: appUsesSdk?.let { getAttr(it, ANDROID_NS, "minSdkVersion")?.toIntOrNull() }
            ?: 1
        val overrideLibs = appUsesSdk?.let { toolsList(it, "overrideLibrary") }?.toSet() ?: emptySet()

        libraries.forEachIndexed { i, libXml ->
            val name = libraryNames.getOrNull(i) ?: "library #${i + 1}"
            val libDoc = runCatching { parse(libXml) }.getOrNull()
            if (libDoc == null) {
                messages += Message(Severity.WARNING, "skipping $name: not valid XML")
                return@forEachIndexed
            }
            substitutePlaceholders(libDoc.documentElement, placeholders, name, messages)
            val libPkg = libDoc.documentElement.getAttribute("package").ifEmpty { null }
            checkLibraryMinSdk(libDoc.documentElement, name, libPkg, effectiveAppMin, overrideLibs, messages)
            if (libPkg != null) expandClassNames(libDoc.documentElement, libPkg)
            mergeElement(mergedDoc.documentElement, libDoc.documentElement, mergedDoc, name, libPkg, messages)
        }

        applyRemovals(mergedDoc.documentElement)
        stripToolsArtifacts(mergedDoc.documentElement)
        return Result(serialize(mergedDoc), messages)
    }

    private fun mergeElement(into: Element, from: Element, doc: Document, lib: String, libPkg: String?, msgs: MutableList<Message>) {
        when (toolsNode(into)) {
            "replace", "remove", "removeAll" -> return
        }
        mergeAttributes(into, from, doc, lib, msgs)
        if (toolsNode(into) == "mergeOnlyAttributes") return
        mergeChildren(into, from, doc, lib, libPkg, msgs)
    }

    private fun mergeAttributes(into: Element, from: Element, doc: Document, lib: String, msgs: MutableList<Message>) {
        val replace = toolsList(into, "replace")
        val strict = toolsNode(into) == "strict"
        val attrs = from.attributes
        for (i in 0 until attrs.length) {
            val a = attrs.item(i) as Attr
            if (a.namespaceURI == TOOLS_NS || isXmlnsDecl(a)) continue
            val ns = a.namespaceURI
            val local = a.localName ?: a.name
            if (isPrimaryAuthoritative(into, ns, local)) continue
            val higher = getAttr(into, ns, local)
            when {
                higher == null -> setAttr(into, doc, a)
                higher == a.value -> {}
                local in replace -> {}
                strict -> msgs += Message(Severity.ERROR, "manifest conflict on @${a.name} (\"$higher\" vs \"${a.value}\" from $lib); tools:strict")
                else -> msgs += Message(Severity.WARNING, "manifest attribute @${a.name} differs (kept \"$higher\", $lib has \"${a.value}\")")
            }
        }
    }

    private fun mergeChildren(into: Element, from: Element, doc: Document, lib: String, libPkg: String?, msgs: MutableList<Message>) {
        val existing = childElements(into).associateBy { nodeKey(it) }
        val removeAllTypes = childElements(into)
            .filter { toolsNode(it) == "removeAll" }
            .associate { it.tagName to toolsAttr(it, "selector") }
        for (child in childElements(from)) {
            val type = child.tagName
            if (removeAllTypes.containsKey(type)) {
                val selector = removeAllTypes[type]
                if (selector == null || selector == libPkg) continue
            }
            val match = existing[nodeKey(child)]
            if (match == null) {
                if (type == "uses-sdk") continue
                into.appendChild(doc.importNode(child, true))
            } else when (toolsNode(match)) {
                "remove", "removeAll", "replace" -> {}
                else -> mergeElement(match, child, doc, lib, libPkg, msgs)
            }
        }
    }

    private fun checkLibraryMinSdk(
        libRoot: Element,
        lib: String,
        libPkg: String?,
        appMin: Int,
        overrideLibs: Set<String>,
        msgs: MutableList<Message>,
    ) {
        val libUsesSdk = childElements(libRoot).firstOrNull { it.tagName == "uses-sdk" } ?: return
        val libMin = getAttr(libUsesSdk, ANDROID_NS, "minSdkVersion")?.toIntOrNull() ?: return
        if (libMin <= appMin || (libPkg != null && libPkg in overrideLibs)) return
        msgs += Message(Severity.ERROR, "uses-sdk:minSdkVersion $appMin cannot be smaller than version $libMin declared in $lib")
    }

    private fun isPrimaryAuthoritative(into: Element, ns: String?, local: String): Boolean = when (into.tagName) {
        "manifest" -> ns == null && local == "package"
        "uses-sdk" -> ns == ANDROID_NS && (local == "minSdkVersion" || local == "targetSdkVersion" || local == "maxSdkVersion")
        else -> false
    }

    private fun applyRemovals(root: Element) {
        for (child in childElements(root)) {
            val mode = toolsNode(child)
            if (mode == "remove" || mode == "removeAll") { root.removeChild(child); continue }
            applyRemovals(child)
        }
    }

    private fun stripToolsArtifacts(root: Element) {
        for (local in toolsList(root, "remove")) {
            removeAttrByLocal(root, local)
        }
        val toolsAttrs = ArrayList<Attr>()
        val xmlnsTools = ArrayList<Attr>()
        val attrs = root.attributes
        for (i in 0 until attrs.length) {
            val a = attrs.item(i) as Attr
            if (a.namespaceURI == TOOLS_NS) toolsAttrs += a
            else if (a.value == TOOLS_NS && (a.name == "xmlns:tools" || a.localName == "tools")) xmlnsTools += a
        }
        toolsAttrs.forEach { root.removeAttributeNode(it) }
        xmlnsTools.forEach { runCatching { root.removeAttributeNode(it) } }
        childElements(root).forEach { stripToolsArtifacts(it) }
    }

    private fun nodeKey(e: Element): String {
        val type = e.tagName
        return when (type) {
            "manifest", "application", "uses-sdk", "supports-screens", "compatible-screens",
            "supports-gl-texture" -> type
            "intent-filter", "intent" -> "$type|${intentFilterKey(e)}"
            "data" -> "$type|${dataKey(e)}"
            "uses-feature" -> "$type|${androidAttr(e, "name") ?: "glEs:${androidAttr(e, "glEsVersion")}"}"
            "provider" -> "$type|${androidAttr(e, "name") ?: "auth:${androidAttr(e, "authorities")}"}"
            "screen" -> "$type|${androidAttr(e, "screenSize")}"
            else -> "$type|${androidAttr(e, "name") ?: signatureOf(e)}"
        }
    }

    private fun intentFilterKey(e: Element): String {
        val actions = childElements(e).filter { it.tagName == "action" }.mapNotNull { androidAttr(it, "name") }.sorted()
        val cats = childElements(e).filter { it.tagName == "category" }.mapNotNull { androidAttr(it, "name") }.sorted()
        val data = childElements(e).filter { it.tagName == "data" }.map { dataKey(it) }.sorted()
        return "a=${actions.joinToString(",")};c=${cats.joinToString(",")};d=${data.joinToString(",")}"
    }

    private fun dataKey(e: Element): String {
        val attrs = e.attributes
        val parts = ArrayList<String>()
        for (i in 0 until attrs.length) {
            val a = attrs.item(i) as Attr
            if (a.namespaceURI == ANDROID_NS) parts += "${a.localName}=${a.value}"
        }
        return parts.sorted().joinToString(";")
    }

    private fun signatureOf(e: Element): String {
        val attrs = e.attributes
        val parts = ArrayList<String>()
        for (i in 0 until attrs.length) {
            val a = attrs.item(i) as Attr
            if (a.namespaceURI != TOOLS_NS && !isXmlnsDecl(a)) parts += "${a.name}=${a.value}"
        }
        return parts.sorted().joinToString(";")
    }

    private val PLACEHOLDER = Regex("""\$\{([^}]+)\}""")

    private fun substitutePlaceholders(root: Element, values: Map<String, String>, where: String, msgs: MutableList<Message>) {
        val attrs = root.attributes
        for (i in 0 until attrs.length) {
            val a = attrs.item(i) as Attr
            if ("\${" !in a.value) continue
            a.value = PLACEHOLDER.replace(a.value) { m ->
                val key = m.groupValues[1]
                values[key] ?: run {
                    msgs += Message(Severity.WARNING, "unresolved manifest placeholder \${$key} in @${a.name} ($where)")
                    m.value
                }
            }
        }
        childElements(root).forEach { substitutePlaceholders(it, values, where, msgs) }
    }

    private val CLASS_NAME_ATTRS: Map<String, Set<String>> = mapOf(
        "application" to setOf("name", "backupAgent"),
        "activity" to setOf("name", "parentActivityName"),
        "activity-alias" to setOf("name", "targetActivity"),
        "service" to setOf("name"),
        "receiver" to setOf("name"),
        "provider" to setOf("name"),
        "instrumentation" to setOf("name"),
    )

    private fun expandClassNames(el: Element, pkg: String) {
        CLASS_NAME_ATTRS[el.tagName]?.forEach { local ->
            val attr = el.getAttributeNodeNS(ANDROID_NS, local) ?: return@forEach
            val resolved = resolveClassName(attr.value, pkg)
            if (resolved != attr.value) attr.value = resolved
        }
        childElements(el).forEach { expandClassNames(it, pkg) }
    }

    private fun resolveClassName(name: String, pkg: String): String = when {
        name.isEmpty() -> name
        name[0] == '.' -> pkg + name
        '.' !in name -> "$pkg.$name"
        else -> name
    }

    private fun toolsNode(e: Element): String? = toolsAttr(e, "node")?.lowercase()
    private fun toolsAttr(e: Element, local: String): String? =
        if (e.hasAttributeNS(TOOLS_NS, local)) e.getAttributeNS(TOOLS_NS, local).ifEmpty { null } else null

    private fun toolsList(e: Element, local: String): Set<String> =
        toolsAttr(e, local)?.split(',', ' ')?.map { it.trim() }?.filter { it.isNotEmpty() }
            ?.map { it.substringAfter(':') }?.toSet() ?: emptySet()

    private fun androidAttr(e: Element, local: String): String? =
        if (e.hasAttributeNS(ANDROID_NS, local)) e.getAttributeNS(ANDROID_NS, local).ifEmpty { null } else null

    private fun getAttr(e: Element, ns: String?, local: String): String? =
        if (ns != null) (if (e.hasAttributeNS(ns, local)) e.getAttributeNS(ns, local) else null)
        else (if (e.hasAttribute(local)) e.getAttribute(local) else null)

    private fun setAttr(into: Element, doc: Document, source: Attr) {
        val imported = doc.importNode(source, true) as Attr
        into.setAttributeNodeNS(imported)
    }

    private fun removeAttrByLocal(e: Element, local: String) {
        if (e.hasAttributeNS(ANDROID_NS, local)) e.removeAttributeNS(ANDROID_NS, local)
        if (e.hasAttribute(local)) e.removeAttribute(local)
    }

    private fun isXmlnsDecl(a: Attr): Boolean = a.name == "xmlns" || a.name.startsWith("xmlns:")

    private fun childElements(e: Element): List<Element> {
        val out = ArrayList<Element>()
        val nodes = e.childNodes
        for (i in 0 until nodes.length) (nodes.item(i) as? Element)?.let { out += it }
        return out
    }

    private fun parse(xml: String): Document =
        DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            isExpandEntityReferences = false
        }.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))

    private fun serialize(doc: Document): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        doc.documentElement?.let { writeElement(it, sb, 0) }
        return sb.toString()
    }

    private fun writeElement(el: Element, sb: StringBuilder, depth: Int) {
        val indent = "    ".repeat(depth)
        sb.append(indent).append('<').append(el.tagName)
        val attrs = el.attributes
        for (i in 0 until attrs.length) {
            val a = attrs.item(i) as Attr
            sb.append(' ').append(a.name).append("=\"").append(escapeXml(a.value)).append('"')
        }
        val children = childElements(el)
        if (children.isEmpty()) {
            sb.append("/>\n")
        } else {
            sb.append(">\n")
            children.forEach { writeElement(it, sb, depth + 1) }
            sb.append(indent).append("</").append(el.tagName).append(">\n")
        }
    }

    private fun escapeXml(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) when (c) {
            '&' -> sb.append("&amp;")
            '<' -> sb.append("&lt;")
            '>' -> sb.append("&gt;")
            '"' -> sb.append("&quot;")
            else -> sb.append(c)
        }
        return sb.toString()
    }
}