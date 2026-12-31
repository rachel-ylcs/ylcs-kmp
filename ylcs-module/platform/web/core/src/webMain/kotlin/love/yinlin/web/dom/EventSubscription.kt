@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web.dom

import org.w3c.dom.AbortSignal
import org.w3c.dom.events.*
import kotlin.js.*

fun abortAfter(milliseconds: Double): AbortSignal = timeoutSignal(milliseconds)
private fun timeoutSignal(milliseconds: Double): AbortSignal = js("AbortSignal.timeout(milliseconds)")

/** Closing removes the native listener even when it was registered in the capture phase. */
class EventSubscription internal constructor(private var remove: (() -> Unit)?) : AutoCloseable {
    override fun close() {
        val listener = remove ?: return
        remove = null
        listener()
    }
}

fun EventTarget.on(
    type: String,
    capture: Boolean = false,
    passive: Boolean? = null,
    once: Boolean = false,
    signal: AbortSignal? = null,
    handler: (Event) -> Unit,
): EventSubscription {
    val listener = addListener(this, type, capture, passive ?: false, passive != null, once, signal, handler)
    return EventSubscription { removeListener(this, type, listener, capture) }
}

internal fun addListener(
    target: EventTarget,
    type: String,
    capture: Boolean,
    passive: Boolean,
    hasPassive: Boolean,
    once: Boolean,
    signal: AbortSignal?,
    handler: (Event) -> Unit,
): JsAny = js("""
    {
        const options = { capture, once };
        if (hasPassive) options.passive = passive;
        if (signal !== null) options.signal = signal;
        target.addEventListener(type, handler, options);
        return handler;
    }
""")

private fun removeListener(target: EventTarget, type: String, handler: JsAny, capture: Boolean): Unit =
    js("{ target.removeEventListener(type, handler, capture); }")
