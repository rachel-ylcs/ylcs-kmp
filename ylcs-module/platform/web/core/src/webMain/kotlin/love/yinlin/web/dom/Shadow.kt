@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web.dom

import love.yinlin.web.jsDictionary
import org.w3c.dom.Element
import org.w3c.dom.ShadowRoot
import org.w3c.dom.ShadowRootInit
import kotlin.js.*

fun Element.shadow(open: Boolean = true, delegatesFocus: Boolean = false): ShadowRoot =
    attachShadow(jsDictionary {
        this["mode"] = if (open) "open" else "closed"
        this["delegatesFocus"] = delegatesFocus
    }.unsafeCast<ShadowRootInit>())
