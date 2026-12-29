package love.yinlin.foundation.archive

import kotlinx.io.Source
import love.yinlin.foundation.fs.File
import love.yinlin.foundation.fs.PositionalFileReader

/**
 * 优先使用 filesystem 的同步位置读取。流式文件源向前定位时跳过字节，向后定位时重新打开。
 * 文件内容在使用期间应保持稳定。请在关闭归档读会话之后关闭本输入。
 */
class FileArchiveInput(private val file: File) : ArchiveInput, AutoCloseable {
    override val size: Long = file.metadataSync()?.takeIf { it.isRegularFile }?.size ?: throw ArchiveException("Archive input is not a regular file: ${file.path}")

    private var source: Source? = null
    private var reader: PositionalFileReader? = null
    private var triedPositionalRead = false
    private var cursor = 0L
    private var closed = false

    override fun readAt(position: Long, destination: ByteArray, start: Int, end: Int): Int {
        check(!closed) { "Archive input is closed" }
        require(position >= 0 && start in 0 .. end && end <= destination.size)
        if (start == end) return 0
        if (position >= size) return -1
        val targetEnd = start + minOf(size - position, (end - start).toLong()).toInt()

        if (!triedPositionalRead) {
            reader = PositionalFileReader(file).takeIf { it.supported }
            triedPositionalRead = true
        }
        reader?.let { return it.readAt(position, destination, start, targetEnd) }

        if (position < cursor) releaseSource()
        val input = source ?: file.bufferedSourceSync().also { source = it }
        input.skip(position - cursor)
        cursor = position
        val count = input.readAtMostTo(destination, start, targetEnd)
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
        val handle = reader
        reader = null
        try {
            handle?.close()
        }
        finally {
            releaseSource()
        }
    }
}
