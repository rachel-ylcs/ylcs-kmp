package love.yinlin.foundation.archive

import kotlinx.io.Source

/** 顺序写入归档。会话借用输出和条目源，由调用方管理它们的生命周期。 */
interface ArchiveWriter : AutoCloseable {
    /**
     * 分段读取一个普通文件条目的 [content]，内容长度须与 [entry] 的声明相符。
     * 此方法只消费当前条目的内容。
     */
    fun writeEntry(entry: ArchiveEntry, content: Source)

    /** 写入不含内容的目录条目。 */
    fun writeDirectory(entry: ArchiveEntry)

    /** 写入归档尾部并结束会话。输出的刷新和关闭由调用方负责。 */
    fun finish()

    /** 结束会话。提前关闭会放弃当前归档。 */
    override fun close()
}
