package love.yinlin.foundation.archive

import kotlinx.io.Source

/** 支持从非随机访问输入逐条读取的可选能力。 */
interface SequentialArchiveFormat : ArchiveFormat {
    fun openSequentialReader(input: Source): SequentialArchiveReader
}
