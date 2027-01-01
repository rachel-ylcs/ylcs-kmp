package org.w3c.filesystem

import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface StorageManager : JsAny {
    fun estimate(): Promise<StorageEstimate>
    fun persist(): Promise<JsBoolean>
    fun persisted(): Promise<JsBoolean>
    fun getDirectory(): Promise<FileSystemDirectoryHandle>
}
