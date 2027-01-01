@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.web.binary

import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.ArrayBufferView
import org.w3c.dom.ImageBitmap
import org.w3c.files.Blob
import kotlin.js.*

fun Blob.readArrayBuffer(): Promise<ArrayBuffer> = blobArrayBuffer(this)
fun Blob.toImageBitmap(): Promise<ImageBitmap> = blobImageBitmap(this)

fun binaryBlob(bytes: ArrayBuffer, mimeType: String = ""): Blob = createBinaryBlob(bytes, mimeType)
fun binaryBlob(bytes: ArrayBufferView, mimeType: String = ""): Blob = createBinaryBlob(bytes, mimeType)

private fun createBinaryBlob(bytes: JsAny, mimeType: String): Blob = js("new Blob([bytes], { type: mimeType })")

private fun blobArrayBuffer(blob: Blob): Promise<ArrayBuffer> = js("blob.arrayBuffer()")
private fun blobImageBitmap(blob: Blob): Promise<ImageBitmap> = js("globalThis.createImageBitmap(blob)")
