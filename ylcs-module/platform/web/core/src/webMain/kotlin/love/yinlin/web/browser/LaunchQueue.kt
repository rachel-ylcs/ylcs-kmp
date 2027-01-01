@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.web.browser

import org.w3c.dom.LaunchParams
import org.w3c.dom.Window
import kotlin.js.js

fun Window.onLaunch(consumer: (LaunchParams) -> Unit) = setLaunchConsumer(this, consumer)

private fun setLaunchConsumer(window: Window, consumer: (LaunchParams) -> Unit): Unit = js("{ if (window.launchQueue) window.launchQueue.setConsumer(consumer); }")
