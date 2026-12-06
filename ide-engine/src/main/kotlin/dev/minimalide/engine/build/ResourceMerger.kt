package dev.minimalide.engine.build

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import java.io.StringWriter
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

object ResourceMerger {

    fun merge(resDirs: List<File>, outputDir: File) {
        if (outputDir.exists()) outputDir.deleteRecursively()
        outputDir.mkdirs()

        val valuesBuckets = mutableMapOf<String, MutableMap<String, Element>>()
        val docBuilder = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        val workingDoc = docBuilder.newDocument()

        for (dir in resDirs.filter { it.isDirectory }) {
            dir.walkTopDown().filter { it.isFile }.forEach { file ->
                val rel = file.relativeTo(dir)
                val qualifier = rel.name.substringBefore('/')
                val folderName = file.parentFile.name

                if (folderName.startsWith("values")) {
                    mergeValuesFile(file, folderName, valuesBuckets, workingDoc)
                } else {
                    val dest = File(outputDir, rel.path)
                    dest.parentFile.mkdirs()
                    file.copyTo(dest, overwrite = true)
                }
            }
        }

        writeMergedValues(valuesBuckets, outputDir)
    }

    private fun mergeValuesFile(
        file: File,
        qualifier: String,
        buckets: MutableMap<String, MutableMap<String, Element>>,
        workingDoc: org.w3c.dom.Document,
    ) {
        val parsed = runCatching {
            DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
                .newDocumentBuilder().parse(file)
        }.getOrNull() ?: return

        val root = parsed.documentElement ?: return
        if (root.tagName != "resources") return

        val bucket = buckets.getOrPut(qualifier) { mutableMapOf() }
        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val el = node as Element
            val name = el.getAttribute("name")
            val type = el.getAttribute("type")
            val key = if (name.isEmpty()) "${el.tagName}#$i" else "${el.tagName}|$type|$name"

            val imported = workingDoc.importNode(el, true) as Element
            val prior = bucket[key]

            if (prior != null && el.tagName == "declare-styleable") {
                unionDeclareStyleable(prior, imported)
            } else {
                bucket[key] = imported
            }
        }
    }

    private fun unionDeclareStyleable(target: Element, incoming: Element) {
        val existingAttrNames = mutableSetOf<String>()
        val targetChildren = target.childNodes
        for (i in 0 until targetChildren.length) {
            val n = targetChildren.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName == "attr") {
                existingAttrNames.add(n.getAttribute("name"))
            }
        }

        val incomingChildren = incoming.childNodes
        for (i in 0 until incomingChildren.length) {
            val n = incomingChildren.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName == "attr") {
                val name = n.getAttribute("name")
                if (name !in existingAttrNames) {
                    target.appendChild(n)
                    existingAttrNames.add(name)
                }
            }
        }
    }

    private fun writeMergedValues(
        buckets: Map<String, Map<String, Element>>,
        outputDir: File,
    ) {
        val docBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val transformer = TransformerFactory.newInstance().newTransformer().apply {
            setOutputProperty(OutputKeys.INDENT, "yes")
            setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2")
        }

        for ((qualifier, entries) in buckets) {
            val destDir = File(outputDir, qualifier).apply { mkdirs() }
            val destFile = File(destDir, "values.xml")
            val doc = docBuilder.newDocument()
            val root = doc.createElement("resources")
            doc.appendChild(root)

            for (element in entries.values) {
                root.appendChild(doc.importNode(element, true))
            }

            destFile.writer(Charsets.UTF_8).use { writer ->
                transformer.transform(DOMSource(doc), StreamResult(writer))
            }
        }
    }
}