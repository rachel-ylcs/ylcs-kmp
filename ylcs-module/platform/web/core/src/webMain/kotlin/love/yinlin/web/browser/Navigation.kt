@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.web.browser

import love.yinlin.web.booleanOrNull
import love.yinlin.web.member
import org.w3c.dom.Navigation
import org.w3c.dom.Window
import org.w3c.dom.events.Event

val Window.webNavigation: Navigation? get() = member("navigation")?.unsafeCast<Navigation>()

val Event.navigationStaysInDocument: Boolean get() = member("destination")?.member("sameDocument")?.booleanOrNull() == true

val Window.navigationResponseStatus: Int get() = responseStatus(this)

private fun responseStatus(window: Window): Int = js("""
    {
        const entry = window.performance.getEntriesByType('navigation')[0];
        return entry && entry.responseStatus || 0;
    }
""")
