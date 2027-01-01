@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.web.html

import kotlinx.browser.document
import love.yinlin.web.dom.createElement
import love.yinlin.web.dom.getElementById
import org.w3c.dom.HTMLDivElement
import org.w3c.dom.HTMLTemplateElement
import org.w3c.dom.events.Event
import kotlin.js.*
import kotlin.test.*

class HtmlDomTest {
    @Test
    fun infersTheDomElementTypeFromTheReceivingVariable() {
        val element: HTMLDivElement = createElement { id = "rachel-dom-extension-probe" }
        assertEquals("div", element.localName)
        checkNotNull(document.body).appendChild(element)
        try {
            assertSame(element, getElementById<HTMLDivElement>(element.id))
        }
        finally { element.remove() }
    }

    @Test
    fun mountsTemplateSvgMathMlAndEvents() {
        var clicks = 0
        val fragment = htmlFragment {
            button {
                id = "probe"
                text("<text>")
                on("click", once = true) { clicks++ }
            }
            template { span { text("template text") } }
            svg {
                tag("foreignObject") { div { text("HTML") } }
                tag("use") { attr("xlink:href", "#shape") }
            }
            math { tag("mi") { text("x") } }
        }
        val host = document.createElement("div")
        fragment.mount(host)
        val button = assertNotNull(host.querySelector("#probe"))
        assertEquals("<text>", button.textContent)
        button.dispatchEvent(Event("click"))
        button.dispatchEvent(Event("click"))
        assertEquals(1, clicks)
        assertFalse(fragment.render().contains("onclick"))
        val template = assertNotNull(host.querySelector("template")).unsafeCast<HTMLTemplateElement>()
        assertEquals("template text", template.content.textContent)
        assertEquals(HtmlNamespace.Svg.uri, host.querySelector("svg use")?.namespaceURI)
        assertEquals(HtmlNamespace.Html.uri, host.querySelector("foreignObject div")?.namespaceURI)
        assertEquals(HtmlNamespace.MathMl.uri, host.querySelector("math mi")?.namespaceURI)
    }

    @Test
    fun parsesTrustedMarkupInItsParentContext() {
        val body = document.createElement("tbody")
        body.appendHtml { trustedMarkup("<tr><td>cell</td></tr>") }
        assertEquals("cell", body.querySelector("tr > td")?.textContent)
    }
}
