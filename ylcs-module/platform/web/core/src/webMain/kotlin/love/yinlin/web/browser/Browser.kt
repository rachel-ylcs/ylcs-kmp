@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web.browser

import love.yinlin.web.jsGlobal
import love.yinlin.web.member
import org.w3c.dom.Document
import org.w3c.dom.Window
import kotlin.js.*

/** The globals of the calling window or worker. Access is lazy and works in either realm. */
object Browser {
    val global: JsAny get() = jsGlobal
    val window: Window? get() = currentWindow()
    val document: Document? get() = window?.document

    /** Reads a global in this realm. An unavailable or nullish global returns null. */
    operator fun get(name: String): JsAny? = global.member(name)

    fun supports(name: String): Boolean = this[name] != null
}

private fun currentWindow(): Window? = js("typeof window === 'undefined' ? null : window")
