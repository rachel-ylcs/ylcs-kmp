package love.yinlin.foundation.archive

import kotlinx.io.Sink

interface ArchiveFormat {
    fun openReader(input: ArchiveInput): ArchiveReader
    fun openWriter(output: Sink): ArchiveWriter
}
