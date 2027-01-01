package org.w3c.dom

import org.w3c.filesystem.FileSystemHandle

@OptIn(ExperimentalWasmJsInterop::class)
external interface LaunchParams : JsAny {
    val targetURL: String?
    val files: JsArray<FileSystemHandle>
}
