package love.yinlin.web.html

import org.w3c.dom.AbortSignal
import org.w3c.dom.events.Event

@HtmlDsl
class HtmlElementScope internal constructor(private val element: HtmlElementNode) : HtmlScope(element.children, element.namespace, element) {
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

    fun on(type: String, capture: Boolean = false, passive: Boolean? = null, once: Boolean = false, signal: AbortSignal? = null, handler: (Event) -> Unit) {
        val events = element.events ?: mutableListOf<HtmlEvent>().also { element.events = it }
        events.add(HtmlEvent(type, capture, passive, once, signal, handler))
    }
}
