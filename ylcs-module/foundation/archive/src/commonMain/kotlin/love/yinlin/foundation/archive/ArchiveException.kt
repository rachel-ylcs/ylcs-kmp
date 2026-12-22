package love.yinlin.foundation.archive

/** 归档结构、条目内容或校验不符合预期。 */
open class ArchiveException(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)
