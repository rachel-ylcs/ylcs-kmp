package love.yinlin.foundation.text.semver

internal fun Char.isAsciiDigit(): Boolean = this in '0' .. '9'

internal fun Char.isAsciiLetter(): Boolean = this in 'A' .. 'Z' || this in 'a' .. 'z'

internal fun Char.isAsciiLetterOrDigit(): Boolean = isAsciiDigit() || isAsciiLetter()

/**
 * SemVer 版本与范围扫描器，错误位置会加上 [baseOffset] 映射回原始输入偏移。
 */
internal class SemVerScanner(private val source: String, private val baseOffset: Int = 0) {
    var index: Int = 0
        private set

    val length: Int get() = source.length

    fun eof(): Boolean = index >= length

    fun current(): Char = source[index]

    fun advance(): Char = source[index++]

    fun fail(message: String, at: Int = index): Nothing = throw SemVerParseException(message, baseOffset + at)

    fun expect(char: Char) {
        if (eof() || source[index] != char) fail("Expected '$char'")
        index++
    }

    fun readVersionNumber(): Int {
        val start = index
        if (eof() || !source[index].isAsciiDigit()) fail("Expected a numeric component")
        var value = 0
        while (!eof() && source[index].isAsciiDigit()) {
            val digit = source[index] - '0'
            if (value > (Int.MAX_VALUE - digit) / 10) fail("Numeric component is too large", start)
            value = value * 10 + digit
            index++
        }
        if (index - start > 1 && source[start] == '0') fail("Numeric component must not have leading zeros", start)
        return value
    }

    fun readPartialComponent(): Int? {
        if (eof()) fail("Expected a version component")
        val c = source[index]
        if (c == '*' || c == 'x' || c == 'X') {
            index++
            return null
        }
        return readVersionNumber()
    }

    fun readWildcardOnlyComponent() {
        if (eof()) fail("Expected a version component")
        val c = source[index]
        if (c != '*' && c != 'x' && c != 'X') fail("Wildcard component must be followed by a wildcard or omitted")
        index++
    }

    fun readIdentifier(prerelease: Boolean): String {
        val start = index
        while (!eof()) {
            val c = source[index]
            if (c.isAsciiLetterOrDigit() || c == '-') index++
            else break
        }
        if (index == start) fail(if (prerelease) "Expected a prerelease identifier" else "Expected a build identifier")
        val identifier = source.substring(start, index)
        if (prerelease && identifier.length > 1 && identifier[0] == '0' && identifier.all { it.isAsciiDigit() }) fail("Numeric prerelease identifiers must not have leading zeros", start)
        return identifier
    }
}
