package love.yinlin.web.html

import org.w3c.dom.Document
import org.w3c.dom.DocumentFragment
import org.w3c.dom.Node

fun htmlFragment(block: HtmlScope.() -> Unit): HtmlFragment {
    val children = mutableListOf<HtmlNode>()
    HtmlScope(children, HtmlNamespace.Html).block()
    return HtmlFragment(children)
}

fun htmlString(block: HtmlScope.() -> Unit): String = htmlFragment(block).render()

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

fun Appendable.appendHtml(block: HtmlScope.() -> Unit): Appendable = apply {
    htmlFragment(block).writeTo(this)
}
