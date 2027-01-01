package org.w3c.filesystem

import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.ArrayBufferView

@OptIn(ExperimentalWasmJsInterop::class)
external interface FileSystemSyncAccessHandle : JsAny {
    fun close()
    fun flush()
    fun getSize(): Double
    fun read(buffer: ArrayBuffer, options: JsAny = definedExternally): Double
    fun read(buffer: ArrayBufferView, options: JsAny = definedExternally): Double
    fun truncate(newSize: Double)
    fun write(buffer: ArrayBuffer, options: JsAny = definedExternally): Double
    fun write(buffer: ArrayBufferView, options: JsAny = definedExternally): Double
}
