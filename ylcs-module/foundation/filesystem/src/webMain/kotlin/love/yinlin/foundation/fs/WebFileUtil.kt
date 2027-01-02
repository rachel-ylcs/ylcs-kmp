@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.foundation.fs

import kotlinx.coroutines.await
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.Sink
import kotlinx.io.Source
import kotlinx.io.buffered
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.catchingError
import love.yinlin.io.ArrayBufferSource
import love.yinlin.io.WebFileSink
import love.yinlin.lang.asArray
import love.yinlin.web.binary.readArrayBuffer
import love.yinlin.web.collectIterator
import love.yinlin.web.jsDictionary
import love.yinlin.web.nullOnDomException
import org.w3c.filesystem.FileSystemDirectoryHandle
import org.w3c.files.File as W3CFile
import org.w3c.filesystem.FileSystemFileHandle
import org.w3c.filesystem.FileSystemWritableFileStream

internal fun createOption(): JsAny = jsDictionary { this["create"] = true }

internal fun recursiveOption(): JsAny = jsDictionary { this["recursive"] = true }

internal fun writeOption(append: Boolean): JsAny = jsDictionary {
    this["keepExistingData"] = append
    this["mode"] = "exclusive"
}

internal suspend fun FileSystemDirectoryHandle.directory(name: String): FileSystemDirectoryHandle? = getDirectoryHandle(name).nullOnDomException("NotFoundError", "TypeMismatchError").await()

internal suspend fun FileSystemDirectoryHandle.file(name: String): FileSystemFileHandle? = getFileHandle(name).nullOnDomException("NotFoundError", "TypeMismatchError").await()

internal suspend fun FileSystemDirectoryHandle.names(): List<String> = collectIterator<JsString>(keys()).await().asArray.asList()

internal suspend fun FileSystemWritableFileStream.abortAfter(error: Throwable) = Coroutines.wait {
    catchingError { abort().await() }?.let { error.addSuppressed(it) }
}

internal suspend fun FileSystemFileHandle.openWritable(append: Boolean = false): FileSystemWritableFileStream {
    val stream = Coroutines.wait {
        createWritable(writeOption(append)).await()
    }

    return try {
        currentCoroutineContext().ensureActive()
        if (append) {
            val _ = stream.seek(getFile().await().size.toDouble()).await()
        }
        stream
    }
    catch (error: Throwable) {
        stream.abortAfter(error)
        throw error
    }
}

suspend fun FileSystemFileHandle.write(block: suspend (Sink) -> Unit) = Coroutines.io {
    File.writeFileSink(WebFileSink(openWritable()), block)
}

suspend fun W3CFile.openSource(): Source = ArrayBufferSource(readArrayBuffer().await()).buffered()

suspend fun File.browserSnapshot(): W3CFile? = Coroutines.io {
    (this@browserSnapshot as? WebFile)?.snapshot()
}
