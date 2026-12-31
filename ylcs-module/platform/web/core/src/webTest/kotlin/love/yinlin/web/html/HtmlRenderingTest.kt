package love.yinlin.web.html

import kotlin.test.*

class HtmlRenderingTest {
    @Test
    fun rendersEscapedTextAndAttributesAndHandlesVoidElements() {
        val output = StringBuilder("prefix:")
        output.appendHtml {
            div {
                id = "x"
                data("value", "<&\"")
                text("<b>&")
                br()
                input { boolean("disabled", true) }
            }
        }
        assertEquals("prefix:<div id=\"x\" data-value=\"&lt;&amp;&quot;\">&lt;b&gt;&amp;<br><input disabled=\"\"></div>", output.toString())
        assertFailsWith<IllegalStateException> { htmlString { br { text("unexpected") } } }
        assertFailsWith<IllegalArgumentException> { htmlString { div { attr("foo=bar", "x") } } }
    }

    @Test
    fun preservesTextareaLeadingNewlinesAndRejectsRawTextClosers() {
        assertEquals("<textarea>\n\n&lt;&amp;</textarea>", htmlString { textarea { text("\n<&") } })
        assertEquals("<script>const n = 0 < 1;</script>", htmlString { script { text("const n = 0 < 1;") } })
        assertFailsWith<IllegalArgumentException> {
            htmlString {
                script {
                    text("</scr")
                    text("IPT>")
                }
            }
        }
    }

    @Test
    fun rendersHtmlDocumentWithoutBrowserGlobals() {
        val html = htmlDocument("zh-CN") {
            head { title { text("Demo") } }
            body()
        }
        assertEquals("<!doctype html><html lang=\"zh-CN\"><head><title>Demo</title></head><body></body></html>", html)
    }
}
