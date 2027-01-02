@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.web.html

import love.yinlin.lang.then
import love.yinlin.web.dom.addListener
import org.w3c.dom.Document
import org.w3c.dom.DocumentFragment
import org.w3c.dom.Element
import org.w3c.dom.HTMLTemplateElement
import org.w3c.dom.Node

private fun parseFragment(document: Document, context: Element?, markup: String): DocumentFragment = js("""
    {
        if (context === null) {
            const template = document.createElement('template');
            template.innerHTML = markup;
            return template.content;
        }
        const range = document.createRange();
        range.selectNodeContents(context);
        return range.createContextualFragment(markup);
    }
""")

inline value class HtmlFragment internal constructor(private val children: List<HtmlNode>) {
    companion {
        private val newlineSensitiveTags: Set<String> = ["pre", "textarea", "listing"]

        private fun documentForHtml(node: Node): Document = if (node.nodeType.toInt() == 9) node.unsafeCast<Document>() else checkNotNull(node.ownerDocument)

        private fun writeHtmlNodes(output: Appendable, nodes: List<HtmlNode>) {
            for (node in nodes) {
                when (node) {
                    is HtmlElementNode -> writeElement(output, node)
                    is HtmlTextNode -> appendEscaped(output, node.value, attribute = false)
                    is HtmlCommentNode -> output.append("<!--").append(node.value).append("-->")
                    is TrustedHtmlNode -> output.append(node.value)
                }
            }
        }

        private fun writeElement(output: Appendable, element: HtmlElementNode) {
            output.append('<').append(element.name)
            for ([name, value] in element.attributes) {
                output.append(' ').append(name).append("=\"")
                appendEscaped(output, value, attribute = true)
                output.append('"')
            }
            output.append('>')
            if (element.isVoid) return

            if (element.isRawText) {
                val text = buildString {
                    for (child in element.children) append((child as HtmlTextNode).value)
                }
                require(!text.contains("</${element.name}", ignoreCase = true) &&
                        (element.name != "script" || "<!--" !in text)
                ) { "Text would change the HTML parser state inside <${element.name}>" }
                output.append(text)
            }
            else {
                val firstText = element.children.firstOrNull() as? HtmlTextNode
                if (element.namespace == HtmlNamespace.Html && element.name in newlineSensitiveTags && firstText?.value?.startsWith('\n') == true) {
                    output.append('\n')
                }
                writeHtmlNodes(output, element.children)
            }

            output.append("</").append(element.name).append('>')
        }

        private fun appendEscaped(output: Appendable, value: String, attribute: Boolean) {
            var start = 0
            for (index in value.indices) {
                val escape = when (value[index]) {
                    '&' -> "&amp;"
                    '<' -> "&lt;"
                    '>' -> "&gt;"
                    '"' -> if (attribute) "&quot;" else continue
                    '\r' -> "&#13;"
                    else -> continue
                }
                output.append(value, start, index)
                output.append(escape)
                start = index + 1
            }
            output.append(value, start, value.length)
        }

        private fun foreignAttributeNamespace(name: String): String? = when {
            name.startsWith("xlink:") -> "http://www.w3.org/1999/xlink"
            name.startsWith("xml:") -> "http://www.w3.org/XML/1998/namespace"
            name == "xmlns" || name.startsWith("xmlns:") -> "http://www.w3.org/2000/xmlns/"
            else -> null
        }

        private fun appendDom(document: Document, parent: Node, nodes: List<HtmlNode>, context: Element?) {
            for (node in nodes) {
                val child = when (node) {
                    is HtmlElementNode -> createElement(document, node)
                    is HtmlTextNode -> document.createTextNode(node.value)
                    is HtmlCommentNode -> document.createComment(node.value)
                    is TrustedHtmlNode -> parseFragment(document, context, node.value)
                }
                parent.appendChild(child)
            }
        }

        private fun createElement(document: Document, node: HtmlElementNode): Element {
            val element = document.createElementNS(node.namespace.uri, node.name)
            for ([name, value] in node.attributes) {
                val uri = if (node.namespace == HtmlNamespace.Html) null else foreignAttributeNamespace(name)
                if (uri == null) element.setAttribute(name, value)
                else element.setAttributeNS(uri, name, value)
            }
            node.events?.then {
                for (event in it) {
                    addListener(element, event.type, event.capture, event.passive ?: false, event.passive != null, event.once, event.signal, event.handler)
                }
            }
            val content = if (node.namespace == HtmlNamespace.Html && node.name == "template") element.unsafeCast<HTMLTemplateElement>().content else element
            appendDom(document, content, node.children, element)
            return element
        }

        private fun createHtmlDom(document: Document, nodes: List<HtmlNode>, context: Element?): DocumentFragment = document.createDocumentFragment().also { appendDom(document, it, nodes, context) }
    }

    fun render(): String = buildString { writeTo(this) }

    fun writeTo(output: Appendable) {
        writeHtmlNodes(output, children)
    }

    fun createDom(document: Document = kotlinx.browser.document): DocumentFragment = createHtmlDom(document, children, null)

    fun mount(target: Node, document: Document = documentForHtml(target)) {
        val context = if (target.nodeType.toInt() == 1) target.unsafeCast<Element>() else null
        val fragment = createHtmlDom(document, children, context)
        val parent = if (context?.localName == "template" && context.namespaceURI == HtmlNamespace.Html.uri) {
            context.unsafeCast<HTMLTemplateElement>().content
        }
        else target
        parent.appendChild(fragment)
    }
}
