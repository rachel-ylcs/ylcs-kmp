package love.yinlin.web.html

internal fun writeHtmlNodes(output: Appendable, nodes: List<HtmlNode>) {
    for (node in nodes) {
        when (node) {
            is HtmlElementNode -> writeElement(output, node)
            is HtmlTextNode -> output.appendEscaped(node.value, attribute = false)
            is HtmlCommentNode -> output.append("<!--").append(node.value).append("-->")
            is TrustedHtmlNode -> output.append(node.value)
        }
    }
}

private fun writeElement(output: Appendable, element: HtmlElementNode) {
    output.append('<').append(element.name)
    for ((name, value) in element.attributes) {
        output.append(' ').append(name).append("=\"")
        output.appendEscaped(value, attribute = true)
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

private fun Appendable.appendEscaped(value: String, attribute: Boolean) {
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
        append(value, start, index)
        append(escape)
        start = index + 1
    }
    append(value, start, value.length)
}

private val newlineSensitiveTags: Set<String> = ["pre", "textarea", "listing"]
