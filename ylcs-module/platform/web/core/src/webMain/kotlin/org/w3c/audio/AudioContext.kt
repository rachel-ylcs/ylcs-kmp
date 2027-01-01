package org.w3c.audio

import org.khronos.webgl.ArrayBuffer
import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface AudioContext : JsAny {
    fun decodeAudioData(buffer: ArrayBuffer): Promise<AudioBuffer>
    fun close(): Promise<JsAny?>
}
