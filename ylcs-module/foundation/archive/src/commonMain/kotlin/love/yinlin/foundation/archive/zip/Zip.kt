package love.yinlin.foundation.archive.zip

import kotlinx.io.Sink
import love.yinlin.foundation.archive.ArchiveFormat
import love.yinlin.foundation.archive.ArchiveInput
import love.yinlin.foundation.archive.ArchiveReader
import love.yinlin.foundation.archive.ArchiveWriter

class Zip : ArchiveFormat {
    override fun openReader(input: ArchiveInput): ArchiveReader = ZipReader(input)
    override fun openWriter(output: Sink): ArchiveWriter = ZipWriter(output)
}
