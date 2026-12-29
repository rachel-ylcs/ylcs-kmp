package love.yinlin.foundation.fs

import java.io.File as JFile
import kotlinx.io.RawSink
import kotlinx.io.RawSource
import kotlinx.io.asSink
import kotlinx.io.asSource
import kotlinx.io.files.FileMetadata
import love.yinlin.coroutines.Coroutines
import love.yinlin.coroutines.IOCoroutine
import love.yinlin.exception.catching
import java.io.IOException
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes

internal class JvmFile private constructor(private val delegate: JFile) : File() {
    companion {
        fun from(uri: String): File = JvmFile(JFile(uri))

        fun from(parent: File, vararg parts: String): File {
            var jFile = JFile(parent.path)
            for (part in parts) jFile = jFile.resolve(part)
            return JvmFile(jFile)
        }
    }

    override val name: String get() = delegate.name
    override val isAbsolute: Boolean get() = delegate.isAbsolute
    override val parent: File? get() = delegate.parentFile?.let(::JvmFile)

    override fun toString(): String = delegate.toString()
    override fun equals(other: Any?): Boolean = delegate == (other as? JvmFile)?.delegate
    override fun hashCode(): Int = delegate.hashCode()

    @IOCoroutine
    override suspend fun metadata(): FileMetadata? = Coroutines.io { metadataSync() }

    override fun metadataSync(): FileMetadata? = try {
        val attributes = Files.readAttributes(delegate.toPath(), BasicFileAttributes::class.java)
        FileMetadata(attributes.isRegularFile, attributes.isDirectory, if (attributes.isRegularFile) attributes.size() else -1L)
    }
    catch (_: IOException) { null }
    catch (_: InvalidPathException) { null }

    @IOCoroutine
    override suspend fun delete() = Coroutines.io { deleteSync() }

    override fun deleteSync() {
        if (delegate.exists()) delegate.delete()
    }

    @IOCoroutine
    override suspend fun mkdir() = Coroutines.io { mkdirSync() }

    override fun mkdirSync() { delegate.mkdirs() }

    @IOCoroutine
    override suspend fun move(dst: File) = Coroutines.io { moveSync(dst) }

    override fun moveSync(dst: File) {
        catching {
            Files.move(delegate.toPath(), JFile(dst.path).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    @IOCoroutine
    override suspend fun rawSource(): RawSource = Coroutines.io { rawSourceSync() }

    override fun rawSourceSync(): RawSource = FileInputStream(delegate).asSource()

    override fun openPositionalReaderSync(): PositionalFileReader {
        val channel = FileInputStream(delegate).channel
        return object : PositionalFileReader {
            override fun readAt(position: Long, destination: ByteArray, start: Int, end: Int): Int {
                require(position >= 0 && start in 0 .. end && end <= destination.size)
                if (start == end) return 0
                return channel.read(ByteBuffer.wrap(destination, start, end - start), position)
            }

            override fun close() = channel.close()
        }
    }

    @IOCoroutine
    override suspend fun rawSink(append: Boolean): RawSink = Coroutines.io { rawSinkSync(append) }

    override fun rawSinkSync(append: Boolean): RawSink = FileOutputStream(delegate, append).asSink()

    @IOCoroutine
    override suspend fun list(): List<File> = Coroutines.io { listSync() }

    override fun listSync(): List<File> {
        val fileList = if (delegate.isDirectory) delegate.list() else null
        return fileList?.map { File(this, it) } ?: []
    }
}
