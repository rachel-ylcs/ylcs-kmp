package love.yinlin.web.browser

import org.khronos.webgl.Int8Array

@OptIn(ExperimentalWasmJsInterop::class)
fun fillRandomValues(bytes: Int8Array): Int8Array = js("globalThis.crypto.getRandomValues(bytes)")
