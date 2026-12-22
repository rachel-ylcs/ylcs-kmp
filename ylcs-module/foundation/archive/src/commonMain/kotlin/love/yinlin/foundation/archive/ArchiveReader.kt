package love.yinlin.foundation.archive

import kotlinx.io.Sink
import kotlinx.io.Source

/**
 * 按目录索引读取条目。会话借用输入，调用方负责输入的生命周期。
 * 会话按顺序使用，一次只打开一个条目源。
 */
interface ArchiveReader : AutoCloseable {
    /**
     * 按归档顺序列出元数据，无需解压条目正文。
     * 同名条目分别保留，其索引在会话内保持稳定。
     */
    val entries: List<ArchiveEntry>

    /**
     * 打开 [entries] 中指定索引的普通文件内容。调用方负责关闭返回的源。
     * 可读取前缀后提前关闭。持续读取到 EOF 才完成该格式提供的完整条目校验。
     * 关闭归档读会话会使仍打开的条目源失效。
     */
    fun openEntry(index: Int): Source
}

/** 将选定条目的完整内容写到调用方提供的输出。 */
fun ArchiveReader.copyEntryTo(index: Int, output: Sink): Long = openEntry(index).use { it.transferTo(output) }
