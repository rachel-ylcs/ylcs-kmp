package org.w3c.filesystem

import org.w3c.files.File
import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface FileSystemFileHandle : FileSystemHandle {
    fun createSyncAccessHandle(options: JsAny = definedExternally): Promise<FileSystemSyncAccessHandle>
    fun getFile(): Promise<File>
    fun createWritable(options: JsAny = definedExternally): Promise<FileSystemWritableFileStream>
}
