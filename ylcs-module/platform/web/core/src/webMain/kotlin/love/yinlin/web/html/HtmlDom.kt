@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web.html

import love.yinlin.lang.then
import love.yinlin.web.dom.addListener
import org.w3c.dom.*
import kotlin.js.*

internal fun createHtmlDom(document: Document, nodes: List<HtmlNode>, context: Element?): DocumentFragment =
    document.createDocumentFragment().also { appendDom(document, it, nodes, context) }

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
    for ((name, value) in node.attributes) {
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

private fun foreignAttributeNamespace(name: String): String? = when {
    name.startsWith("xlink:") -> "http://www.w3.org/1999/xlink"
    name.startsWith("xml:") -> "http://www.w3.org/XML/1998/namespace"
    name == "xmlns" || name.startsWith("xmlns:") -> "http://www.w3.org/2000/xmlns/"
    else -> null
}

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
