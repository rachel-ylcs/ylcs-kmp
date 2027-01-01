@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.web.dom

import love.yinlin.web.jsDictionary
import org.w3c.dom.MutationObserver
import org.w3c.dom.MutationObserverInit
import org.w3c.dom.Node

fun MutationObserver.observeSubtree(node: Node) {
    val init = jsDictionary {
        this["childList"] = true
        this["subtree"] = true
        this["characterData"] = true
        this["attributes"] = true
    }.unsafeCast<MutationObserverInit>()
    observe(node, init)
}
