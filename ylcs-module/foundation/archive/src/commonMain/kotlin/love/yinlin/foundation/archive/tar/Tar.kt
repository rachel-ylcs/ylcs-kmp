package love.yinlin.foundation.archive.tar

import kotlinx.io.Sink
import kotlinx.io.Source
import love.yinlin.foundation.archive.ArchiveInput
import love.yinlin.foundation.archive.ArchiveReader
import love.yinlin.foundation.archive.ArchiveWriter
import love.yinlin.foundation.archive.SequentialArchiveFormat
import love.yinlin.foundation.archive.SequentialArchiveReader

class Tar : SequentialArchiveFormat {
    override fun openReader(input: ArchiveInput): ArchiveReader = TarReader(input)
    override fun openSequentialReader(input: Source): SequentialArchiveReader = TarSequentialReader(input)
    override fun openWriter(output: Sink): ArchiveWriter = TarWriter(output)
}
