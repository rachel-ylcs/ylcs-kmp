package love.yinlin.foundation.archive

import kotlinx.io.Source

/** 顺序读取归档条目。会话借用输入，一次只打开一个条目源。 */
interface SequentialArchiveReader : AutoCloseable {
    /** 前移至下一条目，返回 null 表示正常结束。打开的条目源须先关闭。 */
    fun nextEntry(): ArchiveEntry?

    /**
     * 打开当前普通文件内容，每个条目只可打开一次。调用方负责关闭条目源。
     * 若提前关闭或跳过内容，[nextEntry] 会越过剩余部分。
     * 持续读取到 EOF 才完成该格式提供的完整条目校验。
     */
    fun openEntry(): Source
}
