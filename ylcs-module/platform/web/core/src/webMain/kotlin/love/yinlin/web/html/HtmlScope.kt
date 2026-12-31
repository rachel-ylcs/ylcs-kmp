@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web.html

import org.w3c.dom.AbortSignal
import org.w3c.dom.events.Event
import kotlin.js.ExperimentalWasmJsInterop

@DslMarker
annotation class HtmlDsl

enum class HtmlNamespace(val uri: String) {
    Html("http://www.w3.org/1999/xhtml"),
    Svg("http://www.w3.org/2000/svg"),
    MathMl("http://www.w3.org/1998/Math/MathML"),
}

@HtmlDsl
open class HtmlScope internal constructor(
    private val children: MutableList<HtmlNode>,
    private val namespace: HtmlNamespace,
    private val parent: HtmlElementNode? = null,
) {
    fun tag(name: String, namespace: HtmlNamespace = childNamespace(), block: HtmlElementScope.() -> Unit = {}) {
        require(parent?.isTextOnly != true) { "<${parent?.name}> accepts text only" }
        require(name.isNotEmpty() && name.first().isAsciiLetter() && name.all { it.isAsciiLetter() || it in '0' .. '9' || it in "-_.:" }) {
            "Invalid element name: $name"
        }
        val localName = if (namespace == HtmlNamespace.Html) name.lowercase() else name
        val element = HtmlElementNode(localName, namespace)
        HtmlElementScope(element).block()
        add(element)
    }

    fun text(value: String) {
        require('\u0000' !in value) { "HTML text contains a null character" }
        if (value.isNotEmpty()) add(HtmlTextNode(value))
    }

    operator fun String.unaryPlus() = text(this)

    fun comment(value: String) {
        require(parent?.isTextOnly != true) { "Comments require an element that accepts markup" }
        require(!value.startsWith('>') && !value.startsWith("->") && !value.endsWith("<!-") &&
            "<!--" !in value && "-->" !in value && "--!>" !in value && '\u0000' !in value
        ) { "Invalid HTML comment" }
        add(HtmlCommentNode(value))
    }

    /** Inserts markup already trusted by the caller. DOM output parses it in the parent context. */
    fun trustedMarkup(markup: String) {
        require(parent?.isTextOnly != true) { "Raw markup requires an element that accepts markup" }
        if (markup.isNotEmpty()) add(TrustedHtmlNode(markup))
    }

    private fun childNamespace(): HtmlNamespace {
        if (parent == null) return namespace
        if (namespace == HtmlNamespace.Svg && parent.name in svgHtmlIntegrationPoints) return HtmlNamespace.Html
        if (namespace == HtmlNamespace.MathMl && parent.name == "annotation-xml" &&
            parent.attributes["encoding"]?.lowercase() in mathHtmlEncodings
        ) return HtmlNamespace.Html
        return namespace
    }

    private fun add(node: HtmlNode) {
        check(parent?.isVoid != true) { "<${parent?.name}> cannot have children" }
        children.add(node)
    }
}

@HtmlDsl
class HtmlElementScope internal constructor(private val element: HtmlElementNode) :
    HtmlScope(element.children, element.namespace, element) {
    var id: String?
        get() = element.attributes["id"]
        set(value) = attr("id", value)

    var className: String?
        get() = element.attributes["class"]
        set(value) = attr("class", value)

    var role: String?
        get() = element.attributes["role"]
        set(value) = attr("role", value)

    var hidden: Boolean
        get() = "hidden" in element.attributes
        set(value) = boolean("hidden", value)

    fun attr(name: String, value: String?) {
        require(name.isNotEmpty() && name.none { it <= ' ' || it in "\"'<>/=\\\u007f" }) { "Invalid attribute name: $name" }
        require(value == null || '\u0000' !in value) { "HTML attribute contains a null character" }
        val key = if (element.namespace == HtmlNamespace.Html) name.lowercase() else name
        if (value == null) element.attributes.remove(key)
        else element.attributes[key] = value
    }

    fun boolean(name: String, value: Boolean) = attr(name, if (value) "" else null)
    fun data(name: String, value: String?) = attr("data-$name", value)
    fun aria(name: String, value: String?) = attr("aria-$name", value)
    fun classes(vararg names: String) = attr("class", names.joinToString(" "))

    /** A native listener for DOM output. String output contains only markup. */
    fun on(type: String, capture: Boolean = false, passive: Boolean? = null, once: Boolean = false, signal: AbortSignal? = null, handler: (Event) -> Unit) {
        val events = element.events ?: mutableListOf<HtmlEvent>().also { element.events = it }
        events.add(HtmlEvent(type, capture, passive, once, signal, handler))
    }
}

private fun Char.isAsciiLetter(): Boolean = this in 'a' .. 'z' || this in 'A' .. 'Z'

private val svgHtmlIntegrationPoints: Set<String> = ["foreignObject", "desc", "title"]
private val mathHtmlEncodings: Set<String> = ["text/html", "application/xhtml+xml"]
