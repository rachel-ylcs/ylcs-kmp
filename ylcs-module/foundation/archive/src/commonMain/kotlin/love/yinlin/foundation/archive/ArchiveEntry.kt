package love.yinlin.foundation.archive

import kotlin.time.Instant

/** [path] 是归档中的名称。读取到的名称在用于文件系统前仍需由调用方验证。 */
data class ArchiveEntry(
    val path: String,
    val kind: Kind,
    val size: Long,
    val modifiedAt: Instant? = null,
) {
    enum class Kind {
        FILE,
        DIRECTORY,
        OTHER,
    }
}
