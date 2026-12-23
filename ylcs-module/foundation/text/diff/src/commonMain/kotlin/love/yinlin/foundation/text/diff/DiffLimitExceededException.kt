package love.yinlin.foundation.text.diff

class DiffLimitExceededException(val limit: Long) : IllegalStateException("Diff work exceeds the limit of $limit comparisons.")
