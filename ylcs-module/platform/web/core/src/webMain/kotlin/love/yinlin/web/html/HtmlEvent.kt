package love.yinlin.web.html

import org.w3c.dom.AbortSignal
import org.w3c.dom.events.Event

internal class HtmlEvent(
    val type: String,
    val capture: Boolean,
    val passive: Boolean?,
    val once: Boolean,
    val signal: AbortSignal?,
    val handler: (Event) -> Unit,
)
