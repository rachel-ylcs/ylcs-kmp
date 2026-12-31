@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web.html

import org.w3c.dom.AbortSignal
import org.w3c.dom.events.Event
import kotlin.js.ExperimentalWasmJsInterop

internal sealed interface HtmlNode

internal class HtmlElementNode(val name: String, val namespace: HtmlNamespace) : HtmlNode {
    val attributes = linkedMapOf<String, String>()
    val children = mutableListOf<HtmlNode>()
    var events: MutableList<HtmlEvent>? = null

    val isVoid: Boolean get() = namespace == HtmlNamespace.Html && name in voidTags
    val isRawText: Boolean get() = namespace == HtmlNamespace.Html && name in rawTextTags
    val isTextOnly: Boolean get() = isRawText || namespace == HtmlNamespace.Html && name in textOnlyTags
}

internal class HtmlTextNode(val value: String) : HtmlNode
internal class HtmlCommentNode(val value: String) : HtmlNode
internal class TrustedHtmlNode(val value: String) : HtmlNode

internal class HtmlEvent(
    val type: String,
    val capture: Boolean,
    val passive: Boolean?,
    val once: Boolean,
    val signal: AbortSignal?,
    val handler: (Event) -> Unit,
)

private val voidTags: Set<String> = ["area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "source", "track", "wbr"]
private val rawTextTags: Set<String> = ["script", "style", "iframe", "noembed", "noframes", "noscript"]
private val textOnlyTags: Set<String> = ["textarea", "title"]
