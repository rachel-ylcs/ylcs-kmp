package org.w3c.filesystem

import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface FileSystemHandle : JsAny {
    val name: String
    val kind: String
    fun isSameEntry(other: FileSystemHandle): Promise<JsBoolean>
}
