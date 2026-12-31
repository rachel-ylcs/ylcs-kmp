package love.yinlin.foundation.archive

import kotlinx.io.Source

interface SequentialArchiveFormat : ArchiveFormat {
    fun openSequentialReader(input: Source): SequentialArchiveReader
}
