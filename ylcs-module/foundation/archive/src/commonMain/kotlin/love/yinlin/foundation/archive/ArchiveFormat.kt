package love.yinlin.foundation.archive

import kotlinx.io.Sink

/** 归档格式入口。每次打开均创建独立的读写会话。 */
interface ArchiveFormat {
    fun openReader(input: ArchiveInput): ArchiveReader
    fun openWriter(output: Sink): ArchiveWriter
}
