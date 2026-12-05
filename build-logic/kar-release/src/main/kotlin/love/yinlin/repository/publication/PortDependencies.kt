package love.yinlin.repository.publication

import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

internal class PortDependencies(platform: String, private val version: String, coordinates: List<String>) {
    private val prefix = "love.yinlin.adaptation.$platform."
    private val ports = coordinates.associateBy { it.removePrefix(prefix) }
    private val aliases = if (platform == "harmony") mapOf(
        "org.jetbrains.compose.runtime:runtime" to "androidx.compose.runtime:runtime",
        "org.jetbrains.compose.runtime:runtime-saveable" to "androidx.compose.runtime:runtime-saveable",
    ) else emptyMap()

    private fun replacement(group: String, module: String): String? {
        val artifact = module.replace(Regex("-(mingwx64|linuxx64|macosarm64|ohosarm64)$"), "")
        val requested = "${group.removePrefix(prefix)}:$artifact"
        return ports[aliases[requested] ?: requested]
    }

    fun sourceSet(source: Map<String, Any?>): Map<String, Any?> {
        val dependencies = source["moduleDependency"] as? List<*> ?: return source
        return source + ("moduleDependency" to dependencies.map { dependency ->
            val coordinate = dependency.toString()
            replacement(coordinate.substringBefore(':'), coordinate.substringAfter(':')) ?: coordinate
        }.distinct().sorted())
    }

    fun variant(variant: Map<String, Any?>): Map<String, Any?> {
        val resolved = listOf("dependencies", "dependencyConstraints").filter(variant::containsKey).associateWith { key ->
            (variant.getValue(key) as List<*>).map { record ->
                @Suppress("UNCHECKED_CAST")
                val dependency = record as Map<String, Any?>
                val target = replacement(dependency.getValue("group") as String, dependency.getValue("module") as String)
                if (target == null) dependency
                else dependency + mapOf("group" to target.substringBefore(':'), "module" to target.substringAfter(':'), "version" to mapOf("requires" to version))
            }.distinct()
        }
        return variant + resolved
    }

    fun copyPom(input: File, output: File) {
        val factory = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
            setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
        }
        val pom = factory.newDocumentBuilder().parse(input)
        val dependencies = pom.getElementsByTagName("dependency")
        for (index in 0 ..< dependencies.length) {
            val dependency = dependencies.item(index)
            val fields = (0 ..< dependency.childNodes.length).map { dependency.childNodes.item(it) }.associateBy { it.nodeName }
            val target = replacement(fields.getValue("groupId").textContent, fields.getValue("artifactId").textContent) ?: continue
            fields.getValue("groupId").textContent = target.substringBefore(':')
            fields.getValue("artifactId").textContent = target.substringAfter(':')
            fields["version"]?.textContent = version
        }
        output.parentFile.mkdirs()
        TransformerFactory.newInstance().newTransformer().transform(DOMSource(pom), StreamResult(output))
    }
}
