package love.yinlin.foundation.text.semver

data class VersionComparator(
    val operator: VersionOperator,
    val version: Version,
) {
    val hasPrerelease: Boolean get() = version.prerelease.isNotEmpty()

    fun test(candidate: Version): Boolean = when (operator) {
        VersionOperator.Less -> candidate < version
        VersionOperator.LessOrEqual -> candidate <= version
        VersionOperator.Greater -> candidate > version
        VersionOperator.GreaterOrEqual -> candidate >= version
        VersionOperator.Equal -> candidate.compareTo(version) == 0
    }

    fun matchesPrereleaseTuple(candidate: Version): Boolean = hasPrerelease && candidate.major == version.major && candidate.minor == version.minor && candidate.patch == version.patch

    override fun toString(): String = "${operator.symbol}$version"
}
