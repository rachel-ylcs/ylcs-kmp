package love.yinlin.web.html

@HtmlDsl
open class HtmlScope internal constructor(
    private val children: MutableList<HtmlNode>,
    private val namespace: HtmlNamespace,
    private val parent: HtmlElementNode? = null,
) {
    companion {
        private val svgHtmlIntegrationPoints: Set<String> = ["foreignObject", "desc", "title"]
        private val mathHtmlEncodings: Set<String> = ["text/html", "application/xhtml+xml"]
    }

    private fun childNamespace(): HtmlNamespace {
        if (parent == null) return namespace
        if (namespace == HtmlNamespace.Svg && parent.name in svgHtmlIntegrationPoints) return HtmlNamespace.Html
        if (namespace == HtmlNamespace.MathMl && parent.name == "annotation-xml" && parent.attributes["encoding"]?.lowercase() in mathHtmlEncodings) return HtmlNamespace.Html
        return namespace
    }

    private fun add(node: HtmlNode) {
        check(parent?.isVoid != true) { "<${parent?.name}> cannot have children" }
        children.add(node)
    }

    fun tag(name: String, namespace: HtmlNamespace = childNamespace(), block: HtmlElementScope.() -> Unit = {}) {
        require(parent?.isTextOnly != true) { "<${parent?.name}> accepts text only" }
        require(name.isNotEmpty() && name.first().isLetter() && name.all { it.isLetter() || it in '0' .. '9' || it in "-_.:" }) {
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
        require(!value.startsWith('>') && !value.startsWith("->") && !value.endsWith("<!-") && "<!--" !in value && "-->" !in value && "--!>" !in value && '\u0000' !in value) {
            "Invalid HTML comment"
        }
        add(HtmlCommentNode(value))
    }

    fun trustedMarkup(markup: String) {
        require(parent?.isTextOnly != true) { "Raw markup requires an element that accepts markup" }
        if (markup.isNotEmpty()) add(TrustedHtmlNode(markup))
    }

    fun a(block: HtmlElementScope.() -> Unit = {}) = tag("a", block = block)
    fun abbr(block: HtmlElementScope.() -> Unit = {}) = tag("abbr", block = block)
    fun address(block: HtmlElementScope.() -> Unit = {}) = tag("address", block = block)
    fun area(attributes: HtmlElementScope.() -> Unit = {}) = tag("area", block = attributes)
    fun article(block: HtmlElementScope.() -> Unit = {}) = tag("article", block = block)
    fun aside(block: HtmlElementScope.() -> Unit = {}) = tag("aside", block = block)
    fun audio(block: HtmlElementScope.() -> Unit = {}) = tag("audio", block = block)
    fun b(block: HtmlElementScope.() -> Unit = {}) = tag("b", block = block)
    fun base(attributes: HtmlElementScope.() -> Unit = {}) = tag("base", block = attributes)
    fun bdi(block: HtmlElementScope.() -> Unit = {}) = tag("bdi", block = block)
    fun bdo(block: HtmlElementScope.() -> Unit = {}) = tag("bdo", block = block)
    fun blockquote(block: HtmlElementScope.() -> Unit = {}) = tag("blockquote", block = block)
    fun body(block: HtmlElementScope.() -> Unit = {}) = tag("body", block = block)
    fun br(attributes: HtmlElementScope.() -> Unit = {}) = tag("br", block = attributes)
    fun button(block: HtmlElementScope.() -> Unit = {}) = tag("button", block = block)
    fun canvas(block: HtmlElementScope.() -> Unit = {}) = tag("canvas", block = block)
    fun caption(block: HtmlElementScope.() -> Unit = {}) = tag("caption", block = block)
    fun cite(block: HtmlElementScope.() -> Unit = {}) = tag("cite", block = block)
    fun code(block: HtmlElementScope.() -> Unit = {}) = tag("code", block = block)
    fun col(attributes: HtmlElementScope.() -> Unit = {}) = tag("col", block = attributes)
    fun colgroup(block: HtmlElementScope.() -> Unit = {}) = tag("colgroup", block = block)
    fun data(block: HtmlElementScope.() -> Unit = {}) = tag("data", block = block)
    fun datalist(block: HtmlElementScope.() -> Unit = {}) = tag("datalist", block = block)
    fun dd(block: HtmlElementScope.() -> Unit = {}) = tag("dd", block = block)
    fun del(block: HtmlElementScope.() -> Unit = {}) = tag("del", block = block)
    fun details(block: HtmlElementScope.() -> Unit = {}) = tag("details", block = block)
    fun dfn(block: HtmlElementScope.() -> Unit = {}) = tag("dfn", block = block)
    fun dialog(block: HtmlElementScope.() -> Unit = {}) = tag("dialog", block = block)
    fun div(block: HtmlElementScope.() -> Unit = {}) = tag("div", block = block)
    fun dl(block: HtmlElementScope.() -> Unit = {}) = tag("dl", block = block)
    fun dt(block: HtmlElementScope.() -> Unit = {}) = tag("dt", block = block)
    fun em(block: HtmlElementScope.() -> Unit = {}) = tag("em", block = block)
    fun embed(attributes: HtmlElementScope.() -> Unit = {}) = tag("embed", block = attributes)
    fun fencedframe(block: HtmlElementScope.() -> Unit = {}) = tag("fencedframe", block = block)
    fun fieldset(block: HtmlElementScope.() -> Unit = {}) = tag("fieldset", block = block)
    fun figcaption(block: HtmlElementScope.() -> Unit = {}) = tag("figcaption", block = block)
    fun figure(block: HtmlElementScope.() -> Unit = {}) = tag("figure", block = block)
    fun footer(block: HtmlElementScope.() -> Unit = {}) = tag("footer", block = block)
    fun form(block: HtmlElementScope.() -> Unit = {}) = tag("form", block = block)
    fun h1(block: HtmlElementScope.() -> Unit = {}) = tag("h1", block = block)
    fun h2(block: HtmlElementScope.() -> Unit = {}) = tag("h2", block = block)
    fun h3(block: HtmlElementScope.() -> Unit = {}) = tag("h3", block = block)
    fun h4(block: HtmlElementScope.() -> Unit = {}) = tag("h4", block = block)
    fun h5(block: HtmlElementScope.() -> Unit = {}) = tag("h5", block = block)
    fun h6(block: HtmlElementScope.() -> Unit = {}) = tag("h6", block = block)
    fun head(block: HtmlElementScope.() -> Unit = {}) = tag("head", block = block)
    fun header(block: HtmlElementScope.() -> Unit = {}) = tag("header", block = block)
    fun hgroup(block: HtmlElementScope.() -> Unit = {}) = tag("hgroup", block = block)
    fun hr(attributes: HtmlElementScope.() -> Unit = {}) = tag("hr", block = attributes)
    fun html(block: HtmlElementScope.() -> Unit = {}) = tag("html", block = block)
    fun i(block: HtmlElementScope.() -> Unit = {}) = tag("i", block = block)
    fun iframe(block: HtmlElementScope.() -> Unit = {}) = tag("iframe", block = block)
    fun img(attributes: HtmlElementScope.() -> Unit = {}) = tag("img", block = attributes)
    fun input(attributes: HtmlElementScope.() -> Unit = {}) = tag("input", block = attributes)
    fun ins(block: HtmlElementScope.() -> Unit = {}) = tag("ins", block = block)
    fun kbd(block: HtmlElementScope.() -> Unit = {}) = tag("kbd", block = block)
    fun label(block: HtmlElementScope.() -> Unit = {}) = tag("label", block = block)
    fun legend(block: HtmlElementScope.() -> Unit = {}) = tag("legend", block = block)
    fun li(block: HtmlElementScope.() -> Unit = {}) = tag("li", block = block)
    fun link(attributes: HtmlElementScope.() -> Unit = {}) = tag("link", block = attributes)
    fun main(block: HtmlElementScope.() -> Unit = {}) = tag("main", block = block)
    fun map(block: HtmlElementScope.() -> Unit = {}) = tag("map", block = block)
    fun mark(block: HtmlElementScope.() -> Unit = {}) = tag("mark", block = block)
    fun menu(block: HtmlElementScope.() -> Unit = {}) = tag("menu", block = block)
    fun meta(attributes: HtmlElementScope.() -> Unit = {}) = tag("meta", block = attributes)
    fun meter(block: HtmlElementScope.() -> Unit = {}) = tag("meter", block = block)
    fun nav(block: HtmlElementScope.() -> Unit = {}) = tag("nav", block = block)
    fun noscript(block: HtmlElementScope.() -> Unit = {}) = tag("noscript", block = block)
    fun `object`(block: HtmlElementScope.() -> Unit = {}) = tag("object", block = block)
    fun ol(block: HtmlElementScope.() -> Unit = {}) = tag("ol", block = block)
    fun optgroup(block: HtmlElementScope.() -> Unit = {}) = tag("optgroup", block = block)
    fun option(block: HtmlElementScope.() -> Unit = {}) = tag("option", block = block)
    fun output(block: HtmlElementScope.() -> Unit = {}) = tag("output", block = block)
    fun p(block: HtmlElementScope.() -> Unit = {}) = tag("p", block = block)
    fun picture(block: HtmlElementScope.() -> Unit = {}) = tag("picture", block = block)
    fun pre(block: HtmlElementScope.() -> Unit = {}) = tag("pre", block = block)
    fun progress(block: HtmlElementScope.() -> Unit = {}) = tag("progress", block = block)
    fun q(block: HtmlElementScope.() -> Unit = {}) = tag("q", block = block)
    fun rp(block: HtmlElementScope.() -> Unit = {}) = tag("rp", block = block)
    fun rt(block: HtmlElementScope.() -> Unit = {}) = tag("rt", block = block)
    fun ruby(block: HtmlElementScope.() -> Unit = {}) = tag("ruby", block = block)
    fun s(block: HtmlElementScope.() -> Unit = {}) = tag("s", block = block)
    fun samp(block: HtmlElementScope.() -> Unit = {}) = tag("samp", block = block)
    fun script(block: HtmlElementScope.() -> Unit = {}) = tag("script", block = block)
    fun search(block: HtmlElementScope.() -> Unit = {}) = tag("search", block = block)
    fun section(block: HtmlElementScope.() -> Unit = {}) = tag("section", block = block)
    fun select(block: HtmlElementScope.() -> Unit = {}) = tag("select", block = block)
    fun selectedcontent(block: HtmlElementScope.() -> Unit = {}) = tag("selectedcontent", block = block)
    fun slot(block: HtmlElementScope.() -> Unit = {}) = tag("slot", block = block)
    fun small(block: HtmlElementScope.() -> Unit = {}) = tag("small", block = block)
    fun source(attributes: HtmlElementScope.() -> Unit = {}) = tag("source", block = attributes)
    fun span(block: HtmlElementScope.() -> Unit = {}) = tag("span", block = block)
    fun strong(block: HtmlElementScope.() -> Unit = {}) = tag("strong", block = block)
    fun style(block: HtmlElementScope.() -> Unit = {}) = tag("style", block = block)
    fun sub(block: HtmlElementScope.() -> Unit = {}) = tag("sub", block = block)
    fun summary(block: HtmlElementScope.() -> Unit = {}) = tag("summary", block = block)
    fun sup(block: HtmlElementScope.() -> Unit = {}) = tag("sup", block = block)
    fun table(block: HtmlElementScope.() -> Unit = {}) = tag("table", block = block)
    fun tbody(block: HtmlElementScope.() -> Unit = {}) = tag("tbody", block = block)
    fun td(block: HtmlElementScope.() -> Unit = {}) = tag("td", block = block)
    fun template(block: HtmlElementScope.() -> Unit = {}) = tag("template", block = block)
    fun textarea(block: HtmlElementScope.() -> Unit = {}) = tag("textarea", block = block)
    fun tfoot(block: HtmlElementScope.() -> Unit = {}) = tag("tfoot", block = block)
    fun th(block: HtmlElementScope.() -> Unit = {}) = tag("th", block = block)
    fun thead(block: HtmlElementScope.() -> Unit = {}) = tag("thead", block = block)
    fun time(block: HtmlElementScope.() -> Unit = {}) = tag("time", block = block)
    fun title(block: HtmlElementScope.() -> Unit = {}) = tag("title", block = block)
    fun tr(block: HtmlElementScope.() -> Unit = {}) = tag("tr", block = block)
    fun track(attributes: HtmlElementScope.() -> Unit = {}) = tag("track", block = attributes)
    fun u(block: HtmlElementScope.() -> Unit = {}) = tag("u", block = block)
    fun ul(block: HtmlElementScope.() -> Unit = {}) = tag("ul", block = block)
    fun `var`(block: HtmlElementScope.() -> Unit = {}) = tag("var", block = block)
    fun video(block: HtmlElementScope.() -> Unit = {}) = tag("video", block = block)
    fun wbr(attributes: HtmlElementScope.() -> Unit = {}) = tag("wbr", block = attributes)
    fun svg(block: HtmlElementScope.() -> Unit = {}) = tag("svg", HtmlNamespace.Svg, block)
    fun math(block: HtmlElementScope.() -> Unit = {}) = tag("math", HtmlNamespace.MathMl, block)
}
