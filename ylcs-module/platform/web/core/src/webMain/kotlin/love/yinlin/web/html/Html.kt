@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web.html

import org.w3c.dom.Document
import org.w3c.dom.DocumentFragment
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.w3c.dom.HTMLTemplateElement
import kotlin.js.*

fun htmlFragment(block: HtmlScope.() -> Unit): HtmlFragment {
    val children = mutableListOf<HtmlNode>()
    HtmlScope(children, HtmlNamespace.Html).block()
    return HtmlFragment(children)
}

fun htmlString(block: HtmlScope.() -> Unit): String = htmlFragment(block).render()

fun Appendable.appendHtml(block: HtmlScope.() -> Unit): Appendable = apply {
    htmlFragment(block).writeTo(this)
}

fun htmlDocument(language: String? = null, block: HtmlElementScope.() -> Unit): String = buildString {
    append("<!doctype html>")
    appendHtml {
        html {
            attr("lang", language)
            block()
        }
    }
}

fun Document.createHtml(block: HtmlScope.() -> Unit): DocumentFragment = htmlFragment(block).createDom(this)

fun Node.appendHtml(block: HtmlScope.() -> Unit) = htmlFragment(block).mount(this)

class HtmlFragment internal constructor(private val children: List<HtmlNode>) {
    fun render(): String = buildString { writeTo(this) }

    fun writeTo(output: Appendable) {
        writeHtmlNodes(output, children)
    }

    fun createDom(document: Document = kotlinx.browser.document): DocumentFragment =
        createHtmlDom(document, children, null)

    fun mount(target: Node, document: Document = target.documentForHtml()) {
        val context = if (target.nodeType.toInt() == 1) target.unsafeCast<Element>() else null
        val fragment = createHtmlDom(document, children, context)
        val parent = if (context?.localName == "template" && context.namespaceURI == HtmlNamespace.Html.uri) {
            context.unsafeCast<HTMLTemplateElement>().content
        }
        else target
        parent.appendChild(fragment)
    }
}

private fun Node.documentForHtml(): Document =
    if (nodeType.toInt() == 9) unsafeCast<Document>() else checkNotNull(ownerDocument)
