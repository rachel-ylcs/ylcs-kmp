@file:OptIn(ExperimentalWasmJsInterop::class)

package org.w3c.filesystem

import org.w3c.files.File
import org.w3c.streams.WritableStream
import kotlin.js.*

external interface StorageManager : JsAny {
    fun estimate(): Promise<StorageEstimate>
    fun persist(): Promise<JsBoolean>
    fun persisted(): Promise<JsBoolean>
}

external interface StorageEstimate : JsAny {
    val usage: Double
    val quota: Double
}

external interface FileSystemHandle : JsAny {
    val name: String
    val kind: String
    fun isSameEntry(other: FileSystemHandle): Promise<JsBoolean>
}

external interface FileSystemDirectoryHandle : FileSystemHandle {
    fun getDirectoryHandle(name: String, options: JsAny = definedExternally): Promise<FileSystemDirectoryHandle>
    fun getFileHandle(name: String, options: JsAny = definedExternally): Promise<FileSystemFileHandle>
    fun removeEntry(name: String, options: JsAny = definedExternally): Promise<JsAny?>
}

external interface FileSystemFileHandle : FileSystemHandle {
    fun getFile(): Promise<File>
    fun createWritable(options: JsAny = definedExternally): Promise<FileSystemWritableFileStream>
}

external interface FileSystemWritableFileStream : WritableStream {
    fun write(data: JsAny): Promise<JsAny?>
    fun seek(position: Double): Promise<JsAny?>
    fun truncate(size: Double): Promise<JsAny?>
    fun close(): Promise<JsAny?>
}
