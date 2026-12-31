@file:OptIn(ExperimentalWasmJsInterop::class)

package org.w3c.dom

import org.w3c.dom.events.EventTarget
import kotlin.js.*

external class AbortController : JsAny {
    val signal: AbortSignal
    fun abort(reason: JsAny? = definedExternally)
}

external abstract class AbortSignal : EventTarget {
    val aborted: Boolean
    val reason: JsAny?
    fun throwIfAborted()
}
