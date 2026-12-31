package love.yinlin.foundation.archive

import kotlinx.io.Source

interface ArchiveWriter : AutoCloseable {
    /**
     * 分段读取一个普通文件条目的 [content]，内容长度须与 [entry] 的声明相符
     */
    fun writeEntry(entry: ArchiveEntry, content: Source)

    /** 写入不含内容的目录条目 */
    fun writeDirectory(entry: ArchiveEntry)

    /** 写入归档尾部并结束会话。输出的刷新和关闭由调用方负责 */
    fun finish()

    /** 结束会话。提前关闭会放弃当前归档。 */
    override fun close()
}
