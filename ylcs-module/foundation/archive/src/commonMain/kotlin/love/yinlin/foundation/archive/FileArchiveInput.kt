package love.yinlin.foundation.archive

import kotlinx.io.Source
import love.yinlin.foundation.fs.File

/**
 * 通过 filesystem 的同步文件源读取归档。向前定位时跳过字节，向后定位时重新打开文件源。
 * 文件内容在使用期间应保持稳定。请在关闭归档读会话之后关闭本输入。
 */
class FileArchiveInput(private val file: File) : ArchiveInput, AutoCloseable {
    override val size: Long = file.metadataSync()?.takeIf { it.isRegularFile }?.size
        ?: throw ArchiveException("Archive input is not a regular file: ${file.path}")

    private var source: Source? = null
    private var cursor = 0L
    private var closed = false

    override fun readAt(position: Long, destination: ByteArray, start: Int, end: Int): Int {
        check(!closed) { "Archive input is closed" }
        require(position >= 0 && start in 0 .. end && end <= destination.size)
        if (start == end) return 0
        if (position >= size) return -1

        if (position < cursor) releaseSource()
        val input = source ?: file.bufferedSourceSync().also { source = it }
        input.skip(position - cursor)
        cursor = position
        val count = input.readAtMostTo(destination, start, start + minOf(size - position, (end - start).toLong()).toInt())
        if (count > 0) cursor += count
        return count
    }

    private fun releaseSource() {
        val input = source
        source = null
        cursor = 0L
        input?.close()
    }

    override fun close() {
        closed = true
        releaseSource()
    }
}
