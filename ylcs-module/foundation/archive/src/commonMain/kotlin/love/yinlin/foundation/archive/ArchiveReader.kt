package love.yinlin.foundation.archive

import kotlinx.io.Source

interface ArchiveReader : AutoCloseable {
    /**
     * 按归档顺序列出元数据，无需解压条目正文
     *
     * 同名条目分别保留，其索引在会话内保持稳定
     */
    val entries: List<ArchiveEntry>

    /**
     * 打开 [entries] 中指定索引的普通文件内容。调用方负责关闭返回的源
     *
     * 可读取前缀后提前关闭。持续读取到 EOF 才完成该格式提供的完整条目校验
     *
     * 关闭归档读会话会使仍打开的条目源失效
     */
    fun openEntry(index: Int): Source
}
