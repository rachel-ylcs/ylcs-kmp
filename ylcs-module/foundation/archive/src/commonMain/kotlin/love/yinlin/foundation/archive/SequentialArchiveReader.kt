package love.yinlin.foundation.archive

import kotlinx.io.Source

interface SequentialArchiveReader : AutoCloseable {
    fun nextEntry(): ArchiveEntry?

    fun openEntry(): Source
}
