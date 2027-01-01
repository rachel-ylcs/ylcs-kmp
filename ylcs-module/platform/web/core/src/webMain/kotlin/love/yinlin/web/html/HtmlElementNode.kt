package love.yinlin.web.html

internal class HtmlElementNode(val name: String, val namespace: HtmlNamespace) : HtmlNode {
    companion {
        private val voidTags: Set<String> = ["area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "source", "track", "wbr"]
        private val rawTextTags: Set<String> = ["script", "style", "iframe", "noembed", "noframes", "noscript"]
        private val textOnlyTags: Set<String> = ["textarea", "title"]
    }

    val attributes = linkedMapOf<String, String>()
    val children = mutableListOf<HtmlNode>()
    var events: MutableList<HtmlEvent>? = null

    val isVoid: Boolean get() = namespace == HtmlNamespace.Html && name in voidTags
    val isRawText: Boolean get() = namespace == HtmlNamespace.Html && name in rawTextTags
    val isTextOnly: Boolean get() = isRawText || namespace == HtmlNamespace.Html && name in textOnlyTags
}
