package org.w3c.dom

import org.w3c.dom.events.EventTarget
import kotlin.js.*

@OptIn(ExperimentalWasmJsInterop::class)
actual abstract external class AbortSignal : EventTarget {
    actual val aborted: Boolean
    actual val reason: JsAny?
    actual fun throwIfAborted()
}
