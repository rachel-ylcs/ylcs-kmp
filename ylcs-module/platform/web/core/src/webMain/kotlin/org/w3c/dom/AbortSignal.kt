package org.w3c.dom

import org.w3c.dom.events.EventTarget
import kotlin.js.*

@OptIn(ExperimentalWasmJsInterop::class)
@Suppress("NON_EXTERNAL_TYPE_EXTENDS_EXTERNAL_TYPE")
expect abstract class AbortSignal : EventTarget {
    val aborted: Boolean
    val reason: JsAny?
    fun throwIfAborted()
}
