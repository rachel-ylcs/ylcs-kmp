@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web.dom

import love.yinlin.web.hasMethod
import org.w3c.dom.Document
import org.w3c.dom.ViewTransition
import kotlin.js.*

fun Document.supportsViewTransitions(): Boolean = hasMethod("startViewTransition")

fun Document.startViewTransition(update: () -> Unit): ViewTransition = transition(this, update)

private fun transition(document: Document, update: () -> Unit): ViewTransition =
    js("document.startViewTransition(update)")
