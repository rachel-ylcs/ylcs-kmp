@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.web.browser

import love.yinlin.web.hasMethod
import org.w3c.dom.Window
import org.w3c.filesystem.FileSystemFileHandle
import kotlin.js.*

fun Window.supportsSaveFilePicker(): Boolean = hasMethod("showSaveFilePicker")

fun Window.showSaveFilePicker(options: JsAny): Promise<FileSystemFileHandle> = showSavePicker(this, options)

private fun showSavePicker(window: Window, options: JsAny): Promise<FileSystemFileHandle> = js("window.showSaveFilePicker(options)")
