package love.yinlin.foundation.text.semver

internal object SemVerParser {
    private val ZERO_PRERELEASE: List<String> = ["0"]
    private val NEVER: VersionComparator = VersionComparator(VersionOperator.Less, Version(0, 0, 0, ZERO_PRERELEASE))
    private val STANDALONE_OPERATORS: List<String> = ["~>", ">=", "<=", ">", "<", "=", "~", "^"]

    private enum class RangeOperator { Bare, Equal, Greater, GreaterOrEqual, Less, LessOrEqual, Tilde, Caret }

    private class RangeClause(val text: String, val offset: Int)

    private class RangeToken(val text: String, val offset: Int)

    fun parseVersion(source: String): Version {
        val scanner = SemVerScanner(source)
        if (scanner.eof()) scanner.fail("Version must not be empty")

        val major = scanner.readVersionNumber()
        scanner.expect('.')
        val minor = scanner.readVersionNumber()
        scanner.expect('.')
        val patch = scanner.readVersionNumber()

        val prerelease = if (!scanner.eof() && scanner.current() == '-') {
            scanner.advance()
            readIdentifierList(scanner, true)
        } else []

        val build = if (!scanner.eof() && scanner.current() == '+') {
            scanner.advance()
            readIdentifierList(scanner, false)
        } else []

        if (!scanner.eof()) scanner.fail("Unexpected character '${scanner.current()}'")
        return Version(major, minor, patch, prerelease, build)
    }

    fun parseRange(source: String): VersionRange {
        if (source.isBlank()) return VersionRange.All
        val clauses = splitAlternatives(source)
        val alternatives = ArrayList<List<VersionComparator>>(clauses.size)
        for (clause in clauses) alternatives += parseClause(clause)
        return VersionRange(alternatives)
    }

    private fun readIdentifierList(scanner: SemVerScanner, prerelease: Boolean): List<String> {
        val identifiers: MutableList<String> = []
        while (true) {
            identifiers += scanner.readIdentifier(prerelease)
            if (!scanner.eof() && scanner.current() == '.') {
                scanner.advance()
                continue
            }
            break
        }
        return identifiers
    }

    private fun parsePartial(text: String, baseOffset: Int): PartialVersion {
        val scanner = SemVerScanner(text, baseOffset)
        if (scanner.eof()) scanner.fail("Version component must not be empty")

        val major = scanner.readPartialComponent()
        var wildcardSeen = major == null
        var minor: Int? = null
        var patch: Int? = null

        if (!scanner.eof() && scanner.current() == '.') {
            scanner.advance()
            if (scanner.eof()) scanner.fail("Expected a version component")

            val minorComponent = if (wildcardSeen) {
                scanner.readWildcardOnlyComponent()
                null
            } else scanner.readPartialComponent()

            minor = minorComponent
            if (minorComponent == null) wildcardSeen = true

            if (!scanner.eof() && scanner.current() == '.') {
                scanner.advance()
                if (scanner.eof()) scanner.fail("Expected a version component")

                val patchComponent = if (wildcardSeen) {
                    scanner.readWildcardOnlyComponent()
                    null
                } else scanner.readPartialComponent()

                patch = patchComponent
                if (patchComponent == null) wildcardSeen = true
                if (!scanner.eof() && scanner.current() == '.') scanner.fail("Version must not have more than three components")
            }
        }

        val coreComplete = major != null && minor != null && patch != null

        val prerelease = if (!scanner.eof() && scanner.current() == '-') {
            if (!coreComplete) scanner.fail("Prerelease requires major, minor and patch components")
            scanner.advance()
            readIdentifierList(scanner, true)
        } else []

        if (!scanner.eof() && scanner.current() == '+') {
            if (!coreComplete) scanner.fail("Build metadata requires major, minor and patch components")
            scanner.advance()
            readIdentifierList(scanner, false)
        }

        if (!scanner.eof()) scanner.fail("Unexpected character '${scanner.current()}'")
        return PartialVersion(major, minor, patch, prerelease)
    }

    private fun splitAlternatives(source: String): List<RangeClause> {
        val clauses: MutableList<RangeClause> = []
        var start = 0
        var index = 0

        while (index < source.length) {
            if (source[index] == '|') {
                if (index + 1 >= source.length || source[index + 1] != '|') throw SemVerParseException("Single '|' is not a range separator", index)
                clauses += trimClause(source, start, index, source.length)
                index += 2
                start = index
            } else index++
        }

        clauses += trimClause(source, start, source.length, source.length)
        return clauses
    }

    private fun trimClause(source: String, start: Int, end: Int, totalLength: Int): RangeClause {
        var left = start
        var right = end
        while (left < right && source[left].isWhitespace()) left++
        while (right > left && source[right - 1].isWhitespace()) right--
        if (left == right) throw SemVerParseException("Empty range alternative", left.coerceAtMost(totalLength))
        return RangeClause(source.substring(left, right), left)
    }

    private fun tokenizeClause(clause: RangeClause): List<RangeToken> {
        val tokens: MutableList<RangeToken> = []
        val text = clause.text
        var index = 0

        while (index < text.length) {
            while (index < text.length && text[index].isWhitespace()) index++
            if (index >= text.length) break
            val start = index
            while (index < text.length && !text[index].isWhitespace()) index++
            tokens += RangeToken(text.substring(start, index), clause.offset + start)
        }

        return tokens
    }

    private fun parseClause(clause: RangeClause): List<VersionComparator> {
        val raw = tokenizeClause(clause)
        if (raw.isEmpty()) throw SemVerParseException("Empty range comparator", clause.offset)

        val hyphenIndex = raw.indexOfFirst { it.text == "-" }
        if (hyphenIndex >= 0) {
            if (raw.size != 3 || hyphenIndex != 1) throw SemVerParseException("Hyphen range must be 'low - high'", raw[hyphenIndex].offset)
            val lower = parsePartial(raw[0].text, raw[0].offset)
            val upper = parsePartial(raw[2].text, raw[2].offset)
            return hyphenRange(lower, upper, raw[2].offset)
        }

        val comparators: MutableList<VersionComparator> = []
        for (token in mergeOperators(raw)) comparators += parseComparatorToken(token)
        return comparators
    }

    private fun mergeOperators(tokens: List<RangeToken>): List<RangeToken> {
        val merged = ArrayList<RangeToken>(tokens.size)
        var index = 0
        while (index < tokens.size) {
            val token = tokens[index]
            if (token.text in STANDALONE_OPERATORS && index + 1 < tokens.size) {
                merged += RangeToken(token.text + tokens[index + 1].text, token.offset)
                index += 2
            } else {
                merged += token
                index++
            }
        }
        return merged
    }

    private fun parseComparatorToken(token: RangeToken): List<VersionComparator> {
        val text = token.text
        val operator: RangeOperator
        val prefixLength: Int

        when {
            text.startsWith(">=") -> {
                operator = RangeOperator.GreaterOrEqual
                prefixLength = 2
            }
            text.startsWith("<=") -> {
                operator = RangeOperator.LessOrEqual
                prefixLength = 2
            }
            text.startsWith("~>") -> {
                operator = RangeOperator.Tilde
                prefixLength = 2
            }
            text.startsWith(">") -> {
                operator = RangeOperator.Greater
                prefixLength = 1
            }
            text.startsWith("<") -> {
                operator = RangeOperator.Less
                prefixLength = 1
            }
            text.startsWith("=") -> {
                operator = RangeOperator.Equal
                prefixLength = 1
            }
            text.startsWith("~") -> {
                operator = RangeOperator.Tilde
                prefixLength = 1
            }
            text.startsWith("^") -> {
                operator = RangeOperator.Caret
                prefixLength = 1
            }
            else -> {
                operator = RangeOperator.Bare
                prefixLength = 0
            }
        }

        val rest = text.substring(prefixLength)
        if (rest.isEmpty()) throw SemVerParseException("Expected a version after range operator", token.offset + prefixLength)
        val offset = token.offset + prefixLength
        return desugar(operator, parsePartial(rest, offset), offset)
    }

    private fun desugar(operator: RangeOperator, partial: PartialVersion, offset: Int): List<VersionComparator> {
        val specified = partial.specifiedCount
        return when (operator) {
            RangeOperator.Bare, RangeOperator.Equal -> when {
                specified == 0 -> []
                partial.patch == null -> [
                    VersionComparator(VersionOperator.GreaterOrEqual, lowerBound(partial)),
                    VersionComparator(VersionOperator.Less, upperWildcard(partial, offset)),
                ]
                else -> [VersionComparator(VersionOperator.Equal, lowerBound(partial))]
            }
            RangeOperator.Greater -> when {
                specified == 0 -> [NEVER]
                partial.patch != null -> [VersionComparator(VersionOperator.Greater, lowerBound(partial))]
                partial.minor == null -> [VersionComparator(VersionOperator.GreaterOrEqual, nextMajorRelease(partial.major ?: 0, offset))]
                else -> [VersionComparator(VersionOperator.GreaterOrEqual, nextMinorRelease(partial.major ?: 0, partial.minor, offset))]
            }
            RangeOperator.GreaterOrEqual -> if (specified == 0) [] else [VersionComparator(VersionOperator.GreaterOrEqual, lowerBound(partial))]
            RangeOperator.Less -> when {
                specified == 0 -> [NEVER]
                partial.patch != null -> [VersionComparator(VersionOperator.Less, lowerBound(partial))]
                else -> [VersionComparator(VersionOperator.Less, Version(partial.major ?: 0, partial.minor ?: 0, 0, ZERO_PRERELEASE))]
            }
            RangeOperator.LessOrEqual -> when {
                specified == 0 -> []
                partial.patch != null -> [VersionComparator(VersionOperator.LessOrEqual, lowerBound(partial))]
                else -> [VersionComparator(VersionOperator.Less, upperWildcard(partial, offset))]
            }
            RangeOperator.Tilde -> when {
                specified == 0 -> []
                else -> [
                    VersionComparator(VersionOperator.GreaterOrEqual, lowerBound(partial)),
                    VersionComparator(VersionOperator.Less, upperTilde(partial, offset)),
                ]
            }
            RangeOperator.Caret -> when {
                specified == 0 || partial.major == null -> []
                partial.major > 0 -> [
                    VersionComparator(VersionOperator.GreaterOrEqual, lowerBound(partial)),
                    VersionComparator(VersionOperator.Less, nextMajor(partial.major, offset)),
                ]
                partial.minor == null -> [
                    VersionComparator(VersionOperator.GreaterOrEqual, lowerBound(partial)),
                    VersionComparator(VersionOperator.Less, nextMajor(partial.major, offset)),
                ]
                partial.minor > 0 -> [
                    VersionComparator(VersionOperator.GreaterOrEqual, lowerBound(partial)),
                    VersionComparator(VersionOperator.Less, nextMinor(partial.major, partial.minor, offset)),
                ]
                partial.patch == null -> [
                    VersionComparator(VersionOperator.GreaterOrEqual, lowerBound(partial)),
                    VersionComparator(VersionOperator.Less, nextMinor(partial.major, partial.minor, offset)),
                ]
                else -> [
                    VersionComparator(VersionOperator.GreaterOrEqual, lowerBound(partial)),
                    VersionComparator(VersionOperator.Less, nextPatch(partial.major, partial.minor, partial.patch, offset)),
                ]
            }
        }
    }

    private fun hyphenRange(lower: PartialVersion, upper: PartialVersion, upperOffset: Int): List<VersionComparator> {
        val comparators = ArrayList<VersionComparator>(2)
        if (lower.specifiedCount > 0) comparators += VersionComparator(VersionOperator.GreaterOrEqual, lowerBound(lower))
        when {
            upper.specifiedCount == 0 -> Unit
            upper.patch != null -> comparators += VersionComparator(VersionOperator.LessOrEqual, lowerBound(upper))
            upper.minor == null -> comparators += VersionComparator(VersionOperator.Less, nextMajor(upper.major ?: 0, upperOffset))
            else -> comparators += VersionComparator(VersionOperator.Less, nextMinor(upper.major ?: 0, upper.minor, upperOffset))
        }
        return comparators
    }

    private fun lowerBound(partial: PartialVersion): Version = Version(partial.major ?: 0, partial.minor ?: 0, partial.patch ?: 0, partial.prerelease)

    private fun upperWildcard(partial: PartialVersion, offset: Int): Version = if (partial.minor == null) nextMajor(partial.major ?: 0, offset) else nextMinor(partial.major ?: 0, partial.minor, offset)

    private fun upperTilde(partial: PartialVersion, offset: Int): Version = if (partial.minor == null) nextMajor(partial.major ?: 0, offset) else nextMinor(partial.major ?: 0, partial.minor, offset)

    private fun increment(value: Int, offset: Int, label: String): Int {
        if (value == Int.MAX_VALUE) throw SemVerParseException("$label version component overflow in range bound", offset)
        return value + 1
    }

    private fun nextMajor(major: Int, offset: Int): Version = Version(increment(major, offset, "Major"), 0, 0, ZERO_PRERELEASE)

    private fun nextMinor(major: Int, minor: Int, offset: Int): Version = Version(major, increment(minor, offset, "Minor"), 0, ZERO_PRERELEASE)

    private fun nextPatch(major: Int, minor: Int, patch: Int, offset: Int): Version = Version(major, minor, increment(patch, offset, "Patch"), ZERO_PRERELEASE)

    private fun nextMajorRelease(major: Int, offset: Int): Version = Version(increment(major, offset, "Major"), 0, 0)

    private fun nextMinorRelease(major: Int, minor: Int, offset: Int): Version = Version(major, increment(minor, offset, "Minor"), 0)
}
