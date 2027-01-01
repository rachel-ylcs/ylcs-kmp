@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.foundation.picker

import kotlinx.browser.window
import kotlinx.coroutines.await
import kotlinx.io.Buffer
import kotlinx.io.Sink
import kotlinx.io.Source
import love.yinlin.coroutines.Coroutines
import love.yinlin.data.MimeType
import love.yinlin.exception.catchingError
import love.yinlin.exception.cleaning
import love.yinlin.foundation.PlatformContextProvider
import love.yinlin.foundation.fs.openSource
import love.yinlin.io.Sources
import love.yinlin.uri.ImplicitUri
import love.yinlin.uri.WebFileUri
import love.yinlin.web.browser.showSaveFilePicker
import love.yinlin.web.browser.supportsSaveFilePicker
import love.yinlin.web.dom.EventSubscription
import love.yinlin.web.dom.createElement
import love.yinlin.web.dom.on
import love.yinlin.web.jsDictionary
import love.yinlin.web.nullOnDomException
import org.w3c.dom.HTMLInputElement
import org.w3c.files.File

private fun String.fileExtension(): String? = removePrefix("*").takeIf { value ->
    value.startsWith('.') && value.length in 2 .. 16 && value.drop(1).all { it.isLetterOrDigit() || it in "._-+" } && !value.endsWith('.')
}

private fun acceptTypes(mimeType: List<String>, filter: List<String>): String = (mimeType.filter { it.isNotBlank() && it != MimeType.ANY } + filter.mapNotNull { it.fileExtension() }).distinct().joinToString(",")

actual class Picker actual constructor(context: PlatformContextProvider) : AutoCloseable {
    private var activeInput: HTMLInputElement? = null
    private var dismissInput: (() -> Unit)? = null
    private var closed = false

    private suspend fun selectFiles(maxNum: Int, types: String): List<File>? = Coroutines.sync { future ->
        if (closed || dismissInput != null) {
            future.send()
            return@sync
        }

        val input = createElement<HTMLInputElement> {
            type = "file"
            multiple = maxNum > 1
            accept = types
        }

        var cancelSubscription: EventSubscription? = null
        val cleanup = {
            input.onchange = null
            cancelSubscription?.close()
            cancelSubscription = null
            if (activeInput === input) {
                activeInput = null
                dismissInput = null
            }
        }

        activeInput = input

        val dismiss = {
            cleanup()
            future.send()
        }
        dismissInput = dismiss

        future.clean { cleanup() }

        if (activeInput !== input) return@sync

        cancelSubscription = input.on("cancel") { dismiss() }

        input.onchange = {
            val files = input.files
            cleanup()
            val selected = if (files == null) null else (0 ..< minOf(maxNum, files.length)).mapNotNull(files::item)
            future.send(selected?.takeIf { it.isNotEmpty() })
        }

        if (catchingError { input.click() } != null) dismiss()
    }

    actual suspend fun pickPicture(): Source? = selectFiles(1, MimeType.IMAGE)?.firstOrNull()?.openSource()

    actual suspend fun pickPicture(maxNum: Int): Sources<Source>? {
        require(maxNum > 0)

        val files = selectFiles(maxNum, MimeType.IMAGE) ?: return null
        val sources = Sources<Source>()
        var complete = false

        return cleaning({
            for (file in files) sources += file.openSource()
            complete = true
            sources
        }) { if (!complete) sources.close() }
    }

    actual suspend fun pickFile(mimeType: List<String>, filter: List<String>): Source? = selectFiles(1, acceptTypes(mimeType, filter))?.firstOrNull()?.openSource()

    actual suspend fun pickPath(mimeType: List<String>, filter: List<String>): ImplicitUri? = selectFiles(1, acceptTypes(mimeType, filter))?.firstOrNull()?.let(::WebFileUri)

    actual suspend fun savePath(filename: String, mimeType: String, filter: String): ImplicitUri? {
        if (closed) return null

        val mime = mimeType.takeIf { '/' in it && '*' !in it } ?: MimeType.BINARY
        if (!window.supportsSaveFilePicker()) return DownloadUri(filename, mime)

        val extension = filter.fileExtension()
        val options = jsDictionary {
            this["suggestedName"] = filename
            if (extension != null) {
                array("types") {
                    add(jsDictionary {
                        dictionary("accept") {
                            array(mime) { add(extension) }
                        }
                    })
                }
            }
        }

        return window.showSaveFilePicker(options).nullOnDomException("AbortError").await()?.let(::SaveFileUri)
    }

    actual suspend fun prepareSavePicture(filename: String): Pair<Any, Sink>? = Unit to Buffer()

    actual suspend fun prepareSaveVideo(filename: String): Pair<Any, Sink>? = Unit to Buffer()

    actual suspend fun actualSave(filename: String, origin: Any, sink: Sink) = download(filename, MimeType.BINARY, sink as Buffer)

    actual suspend fun cleanSave(origin: Any, result: Boolean) { }

    actual override fun close() {
        closed = true
        dismissInput?.invoke()
    }
}
