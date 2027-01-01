package org.w3c.filesystem

import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface FileSystemDirectoryHandle : FileSystemHandle {
    fun entries(): JsAny
    fun keys(): JsAny
    fun values(): JsAny
    fun resolve(possibleDescendant: FileSystemHandle): Promise<JsArray<JsString>?>
    fun getDirectoryHandle(name: String, options: JsAny = definedExternally): Promise<FileSystemDirectoryHandle>
    fun getFileHandle(name: String, options: JsAny = definedExternally): Promise<FileSystemFileHandle>
    fun removeEntry(name: String, options: JsAny = definedExternally): Promise<JsAny?>
}
