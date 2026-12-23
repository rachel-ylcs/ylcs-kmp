package love.yinlin.foundation.text.semver

import love.yinlin.exception.catchingNull

/**
 * SemVer 2.0 解析、比较与版本范围求值入口。
 */
object SemVer {
    fun parse(source: String): Version = SemVerParser.parseVersion(source)

    fun tryParse(source: String): Version? = catchingNull { parse(source) }

    fun parseRange(source: String): VersionRange = SemVerParser.parseRange(source)

    fun tryParseRange(source: String): VersionRange? = catchingNull { parseRange(source) }

    fun compare(left: String, right: String): Int = parse(left).compareTo(parse(right))

    fun satisfies(version: Version, range: VersionRange, includePrerelease: Boolean = false): Boolean = range.test(version, includePrerelease)

    fun satisfies(version: String, range: String, includePrerelease: Boolean = false): Boolean = parseRange(range).test(parse(version), includePrerelease)
}
