package love.yinlin.foundation.text.semver

class SemVerParseException internal constructor(
    message: String,
    val offset: Int,
) : IllegalArgumentException("$message at offset $offset.")
