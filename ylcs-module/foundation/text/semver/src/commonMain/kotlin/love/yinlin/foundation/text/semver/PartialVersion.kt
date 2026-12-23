package love.yinlin.foundation.text.semver

internal class PartialVersion(
    val major: Int?,
    val minor: Int?,
    val patch: Int?,
    val prerelease: List<String> = [],
) {
    val specifiedCount: Int get() = when {
        major == null -> 0
        minor == null -> 1
        patch == null -> 2
        else -> 3
    }
}
