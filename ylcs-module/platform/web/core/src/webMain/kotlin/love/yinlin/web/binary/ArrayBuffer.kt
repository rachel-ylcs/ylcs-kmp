@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web.binary

import org.khronos.webgl.ArrayBuffer
import kotlin.js.*

fun resizableArrayBuffer(byteLength: Int, maximumByteLength: Int): ArrayBuffer {
    require(byteLength in 0 .. maximumByteLength)
    return allocateResizable(byteLength, maximumByteLength)
}

val ArrayBuffer.resizable: Boolean get() = isResizable(this)

fun ArrayBuffer.resize(byteLength: Int) {
    require(byteLength >= 0)
    resizeBuffer(this, byteLength)
}

private fun allocateResizable(byteLength: Int, maximumByteLength: Int): ArrayBuffer =
    js("new ArrayBuffer(byteLength, { maxByteLength: maximumByteLength })")
private fun isResizable(buffer: ArrayBuffer): Boolean = js("buffer.resizable === true")
private fun resizeBuffer(buffer: ArrayBuffer, byteLength: Int): Unit = js("{ buffer.resize(byteLength); }")
