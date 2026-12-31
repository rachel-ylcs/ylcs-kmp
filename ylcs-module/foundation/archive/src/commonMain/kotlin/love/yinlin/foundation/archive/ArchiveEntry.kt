package love.yinlin.foundation.archive

import kotlin.time.Instant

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
