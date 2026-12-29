package love.yinlin.foundation.text.semver

/**
 * SemVer 2.0 版本
 *
 * 优先级比较忽略 [build]；[equals] 与 [hashCode] 同样按优先级相等判断
 *
 * 即仅构建元数据不同的两个版本在集合与映射中视为同一版本
 */
data class Version(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val prerelease: List<String> = [],
    val build: List<String> = [],
) : Comparable<Version> {
    companion {
        private fun compareNumericIdentifiers(a: String, b: String): Int = if (a.length != b.length) a.length.compareTo(b.length) else a.compareTo(b)

        private fun comparePrerelease(left: List<String>, right: List<String>): Int {
            if (left.isEmpty() && right.isEmpty()) return 0
            if (left.isEmpty()) return 1
            if (right.isEmpty()) return -1

            val common = minOf(left.size, right.size)
            for (index in 0 ..< common) {
                val a = left[index]
                val b = right[index]
                val aNumeric = a.all(Char::isDigit)
                val bNumeric = b.all(Char::isDigit)
                val comparison = when {
                    aNumeric && bNumeric -> compareNumericIdentifiers(a, b)
                    aNumeric -> -1
                    bNumeric -> 1
                    else -> a.compareTo(b)
                }
                if (comparison != 0) return comparison
            }
            return left.size.compareTo(right.size)
        }
    }

    init {
        require(major >= 0 && minor >= 0 && patch >= 0) { "Version components must not be negative" }
        for (identifier in prerelease) {
            require(identifier.isNotEmpty()) { "Prerelease identifiers must not be empty" }
            require(identifier.all { it.isLetterOrDigit() || it == '-' }) { "Invalid prerelease identifier '$identifier'" }
            require(!(identifier.length > 1 && identifier[0] == '0' && identifier.all(Char::isDigit))) { "Numeric prerelease identifiers must not have leading zeros" }
        }
        for (identifier in build) {
            require(identifier.isNotEmpty()) { "Build identifiers must not be empty" }
            require(identifier.all { it.isLetterOrDigit() || it == '-' }) { "Invalid build identifier '$identifier'" }
        }
    }

    val isPrerelease: Boolean get() = prerelease.isNotEmpty()

    override fun compareTo(other: Version): Int {
        val majorComparison = major.compareTo(other.major)
        if (majorComparison != 0) return majorComparison

        val minorComparison = minor.compareTo(other.minor)
        if (minorComparison != 0) return minorComparison

        val patchComparison = patch.compareTo(other.patch)
        if (patchComparison != 0) return patchComparison

        return comparePrerelease(prerelease, other.prerelease)
    }

    override fun equals(other: Any?): Boolean = other is Version && major == other.major && minor == other.minor && patch == other.patch && prerelease == other.prerelease

    override fun hashCode(): Int = ((major * 31 + minor) * 31 + patch) * 31 + prerelease.hashCode()

    override fun toString(): String = buildString {
        append(major).append('.').append(minor).append('.').append(patch)
        if (prerelease.isNotEmpty()) append('-').append(prerelease.joinToString("."))
        if (build.isNotEmpty()) append('+').append(build.joinToString("."))
    }
}
