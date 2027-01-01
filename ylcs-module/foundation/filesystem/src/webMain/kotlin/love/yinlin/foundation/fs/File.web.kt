@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.foundation.fs

import kotlinx.coroutines.await
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.IOException
import kotlinx.io.RawSink
import kotlinx.io.RawSource
import kotlinx.io.Sink
import kotlinx.io.Source
import kotlinx.io.buffered
import kotlinx.io.files.FileMetadata
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.catchingError
import love.yinlin.io.ArrayBufferSource
import love.yinlin.io.WebFileSink
import love.yinlin.lang.asArray
import love.yinlin.lang.then
import love.yinlin.platform.unsupportedPlatform
import love.yinlin.web.binary.readArrayBuffer
import love.yinlin.web.browser.tryMoveTo
import love.yinlin.web.collectIterator
import love.yinlin.web.jsDictionary
import love.yinlin.web.nullOnDomException
import org.w3c.filesystem.FileSystemDirectoryHandle
import org.w3c.filesystem.FileSystemFileHandle
import org.w3c.filesystem.FileSystemWritableFileStream
import kotlin.js.*

private fun createOption(): JsAny = jsDictionary { this["create"] = true }
private fun recursiveOption(): JsAny = jsDictionary { this["recursive"] = true }
private fun writeOption(append: Boolean): JsAny = jsDictionary {
    this["keepExistingData"] = append
    this["mode"] = "exclusive"
}

suspend fun org.w3c.files.File.openSource(): Source = ArrayBufferSource(readArrayBuffer().await()).buffered()

private suspend fun FileSystemDirectoryHandle.directory(name: String): FileSystemDirectoryHandle? = getDirectoryHandle(name).nullOnDomException("NotFoundError", "TypeMismatchError").await()

private suspend fun FileSystemDirectoryHandle.file(name: String): FileSystemFileHandle? = getFileHandle(name).nullOnDomException("NotFoundError", "TypeMismatchError").await()

private suspend fun FileSystemDirectoryHandle.names(): List<String> = collectIterator<JsString>(keys()).await().asArray.asList()

private suspend fun FileSystemFileHandle.openWritable(append: Boolean = false): FileSystemWritableFileStream {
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

private suspend fun FileSystemWritableFileStream.abortAfter(error: Throwable) = Coroutines.wait {
    catchingError { abort().await() }?.let { error.addSuppressed(it) }
}

internal class WebFile private constructor(private val uri: String, private val segments: List<String>) : File() {
    companion {
        fun from(path: String): WebFile {
            val separators = path.replace('\\', '/')
            val absolute = separators.startsWith('/')
            val segments: MutableList<String> = []

            for (part in separators.split('/')) {
                when (part) {
                    "", "." -> {}
                    ".." -> {
                        require(segments.isNotEmpty()) { "Path escapes the OPFS root: $path" }
                        segments.removeAt(segments.lastIndex)
                    }
                    else -> segments.add(part)
                }
            }

            val prefix = if (absolute) "/" else ""

            return WebFile(prefix + segments.joinToString("/"), segments)
        }
    }

    private suspend fun resolve(parts: List<String>): FileSystemDirectoryHandle? {
        var directory = openOpfs().await()

        for (part in parts) directory = directory.directory(part) ?: return null

        return directory
    }

    private suspend fun parentHandle(): FileSystemDirectoryHandle? = resolve(segments.dropLast(1))

    override val name: String get() = segments.lastOrNull() ?: ""
    override val isAbsolute: Boolean get() = uri.startsWith('/')
    override val parent: File? get() = if (segments.isEmpty() || '/' !in uri) null else from(uri.substringBeforeLast('/').ifEmpty { "/" })

    override fun toString(): String = uri
    override fun equals(other: Any?): Boolean = uri == (other as? WebFile)?.uri
    override fun hashCode(): Int = uri.hashCode()

    override suspend fun metadata(): FileMetadata? = Coroutines.io {
        val parent = parentHandle() ?: return@io null

        if (segments.isEmpty()) return@io FileMetadata(isRegularFile = false, isDirectory = true)

        val handle = parent.file(name)
        if (handle != null) {
            val snapshot = handle.getFile().nullOnDomException("NotFoundError", "TypeMismatchError").await() ?: return@io null
            FileMetadata(isRegularFile = true, isDirectory = false, size = snapshot.size.toDouble().toLong())
        }
        else if (parent.directory(name) != null) FileMetadata(isRegularFile = false, isDirectory = true)
        else null
    }

    override fun metadataSync(): FileMetadata = unsupportedPlatform()

    override suspend fun delete(): Unit = Coroutines.io {
        require(segments.isNotEmpty()) { "Cannot delete the OPFS root" }

        val parent = parentHandle() ?: return@io
        val _ = parent.removeEntry(name).nullOnDomException("NotFoundError").await()
    }

    override fun deleteSync(): Unit = unsupportedPlatform()

    override suspend fun mkdir(): Unit = Coroutines.io {
        var directory = openOpfs().await()

        for (part in segments) directory = directory.getDirectoryHandle(part, createOption()).await()
    }

    override fun mkdirSync(): Unit = unsupportedPlatform()

    override suspend fun move(dst: File): Unit = Coroutines.io {
        val target = from(dst.path)
        require(segments.isNotEmpty() && target.segments.isNotEmpty()) { "Cannot move the OPFS root" }

        val sourceParent = parentHandle() ?: throw IOException("Source not found: $uri")

        val sourceFile = sourceParent.file(name)
        val sourceDirectory = if (sourceFile == null) sourceParent.directory(name) else null

        if (sourceFile == null && sourceDirectory == null) throw IOException("Source not found: $uri")

        if (segments == target.segments) return@io

        require(sourceDirectory == null || target.segments.take(segments.size) != segments) { "Cannot move a directory into itself" }

        val targetParent = target.parentHandle() ?: throw IOException("Destination parent not found: ${target.path}")
        val targetName = target.name

        if (sourceFile != null) {
            if (sourceFile.tryMoveTo(targetParent, targetName).await().toBoolean()) return@io
            copyFile(sourceFile, targetParent, targetName)
        }
        else {
            check(targetParent.file(targetName) == null && targetParent.directory(targetName) == null) { "Destination already exists: ${target.path}" }

            val targetDirectory = Coroutines.wait { targetParent.getDirectoryHandle(targetName, createOption()).await() }
            val copiedEntries: MutableList<Pair<FileSystemDirectoryHandle, String>> = []

            catchingError {
                copyDirectory(checkNotNull(sourceDirectory), targetDirectory, copiedEntries)
            }?.then { error ->
                cleanupCopy(targetParent, targetName, error)
                throw error
            }

            // 按从叶到根的顺序删除已复制条目，保留移动期间新建的其他条目
            for ([directory, entry] in copiedEntries) {
                val _ = directory.removeEntry(entry).nullOnDomException("NotFoundError").await()
            }
        }

        // 保留已经提交的目标，即使删除源失败
        val _ = sourceParent.removeEntry(name).await()
    }

    private suspend fun copyDirectory(
        source: FileSystemDirectoryHandle,
        target: FileSystemDirectoryHandle,
        copiedEntries: MutableList<Pair<FileSystemDirectoryHandle, String>>
    ) {
        for (name in source.names()) {
            val file = source.file(name)

            if (file != null) copyFile(file, target, name)
            else {
                val directory = source.getDirectoryHandle(name).await()
                val child = target.getDirectoryHandle(name, createOption()).await()
                copyDirectory(directory, child, copiedEntries)
            }

            copiedEntries.add(source to name)
        }
    }

    private suspend fun copyFile(source: FileSystemFileHandle, parent: FileSystemDirectoryHandle, name: String) {
        val snapshot = source.getFile().await()
        val existing = parent.file(name)
        val target = existing ?: Coroutines.wait { parent.getFileHandle(name, createOption()).await() }

        catchingError {
            currentCoroutineContext().ensureActive()
            val stream = target.openWritable()

            catchingError {
                stream.write(snapshot).await()
                currentCoroutineContext().ensureActive()
                Coroutines.wait { stream.close().await() }
            }?.then { error ->
                stream.abortAfter(error)
                throw error
            }
        }?.then { error ->
            if (existing == null) cleanupCopy(parent, name, error)
            throw error
        }
    }

    private suspend fun cleanupCopy(parent: FileSystemDirectoryHandle, name: String, error: Throwable) = Coroutines.wait {
        catchingError {
            parent.removeEntry(name, recursiveOption()).nullOnDomException("NotFoundError").await()
        }?.let { error.addSuppressed(it) }
    }

    override fun moveSync(dst: File): Unit = unsupportedPlatform()

    suspend fun snapshot(): org.w3c.files.File? {
        val file = if (segments.isEmpty()) null else parentHandle()?.file(name)
        return file?.getFile()?.await()
    }

    override suspend fun rawSource(): RawSource = Coroutines.io {
        val file = snapshot() ?: throw IOException("Not a file: $uri")
        ArrayBufferSource(file.readArrayBuffer().await())
    }

    override fun rawSourceSync(): RawSource = unsupportedPlatform()

    override suspend fun rawSink(append: Boolean): RawSink {
        require(segments.isNotEmpty()) { "Cannot write to the OPFS root" }

        val parent = parentHandle() ?: throw IOException("Parent directory not found: $uri")

        val file = parent.getFileHandle(name, createOption()).await()

        return WebFileSink(file.openWritable(append))
    }

    override fun rawSinkSync(append: Boolean): RawSink = unsupportedPlatform()

    override suspend fun list(): List<File> = Coroutines.io {
        val directory = resolve(segments) ?: return@io []
        directory.names().map { File(this@WebFile, it) }
    }

    override fun listSync(): List<File> = unsupportedPlatform()
}

suspend fun File.browserSnapshot(): org.w3c.files.File? = Coroutines.io {
    (this@browserSnapshot as? WebFile)?.snapshot()
}

suspend fun FileSystemFileHandle.write(block: suspend (Sink) -> Unit) = Coroutines.io {
    File.writeFileSink(WebFileSink(openWritable()), block)
}
