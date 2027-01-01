package love.yinlin.web.dom

import love.yinlin.web.jsDictionary
import org.w3c.dom.Element
import org.w3c.dom.ShadowRoot
import org.w3c.dom.ShadowRootInit
import kotlin.js.*

@OptIn(ExperimentalWasmJsInterop::class)
fun Element.shadow(open: Boolean = true, delegatesFocus: Boolean = false): ShadowRoot {
    val init = jsDictionary {
        this["mode"] = if (open) "open" else "closed"
        this["delegatesFocus"] = delegatesFocus
    }.unsafeCast<ShadowRootInit>()

    return attachShadow(init)
}
