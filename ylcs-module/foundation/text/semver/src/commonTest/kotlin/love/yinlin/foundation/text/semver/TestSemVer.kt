package love.yinlin.foundation.text.semver

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TestSemVer {
    @Test
    fun parsesValidVersionsAndFormatsThemBack() {
        val version = SemVer.parse("1.2.3-alpha.1+build.5")
        assertEquals(1, version.major)
        assertEquals(2, version.minor)
        assertEquals(3, version.patch)
        assertEquals(["alpha", "1"], version.prerelease)
        assertEquals(["build", "5"], version.build)
        assertTrue(version.isPrerelease)
        assertEquals("1.2.3-alpha.1+build.5", version.toString())

        val release = SemVer.parse("0.0.0")
        assertEquals(Version(0, 0, 0), release)
        assertFalse(release.isPrerelease)
        assertEquals("0.0.0", release.toString())

        assertEquals(["0", "A-z"], SemVer.parse("1.0.0-0.A-z").prerelease)
        assertEquals(["001", "x"], SemVer.parse("1.0.0+001.x").build)
        assertEquals("999999999.0.0", SemVer.parse("999999999.0.0").toString())
    }

    @Test
    fun rejectsInvalidVersionsWithPositions() {
        assertFailsWith<SemVerParseException> { SemVer.parse("") }
        assertFailsWith<SemVerParseException> { SemVer.parse("1.2") }
        assertFailsWith<SemVerParseException> { SemVer.parse("1.2.3.4") }
        assertFailsWith<SemVerParseException> { SemVer.parse("01.2.3") }
        assertFailsWith<SemVerParseException> { SemVer.parse("1.02.3") }
        assertFailsWith<SemVerParseException> { SemVer.parse("1.2.3-01") }
        assertFailsWith<SemVerParseException> { SemVer.parse("1.2.3-") }
        assertFailsWith<SemVerParseException> { SemVer.parse("1.2.3-alpha..1") }
        assertFailsWith<SemVerParseException> { SemVer.parse("1.2.3+") }
        assertFailsWith<SemVerParseException> { SemVer.parse("1.2.3+alpha..1") }
        assertFailsWith<SemVerParseException> { SemVer.parse("1.2.3-alpha_1") }
        assertFailsWith<SemVerParseException> { SemVer.parse("v1.2.3") }
        assertFailsWith<SemVerParseException> { SemVer.parse("1.2.3 ") }
        assertFailsWith<SemVerParseException> { SemVer.parse("99999999999999999999.0.0") }
        assertNull(SemVer.tryParse("not-a-version"))

        val leadingZero = assertFailsWith<SemVerParseException> { SemVer.parse("01.2.3") }
        assertEquals(0, leadingZero.offset)
        val emptyPrerelease = assertFailsWith<SemVerParseException> { SemVer.parse("1.2.3-") }
        assertEquals(6, emptyPrerelease.offset)
        val unexpected = assertFailsWith<SemVerParseException> { SemVer.parse("1.2.3 ") }
        assertEquals(5, unexpected.offset)
        assertFailsWith<IllegalArgumentException> { Version(-1, 0, 0) }
        assertFailsWith<IllegalArgumentException> { Version(1, 0, 0, ["01"]) }
        assertFailsWith<IllegalArgumentException> { Version(1, 0, 0, build = ["bad_char"]) }
    }

    @Test
    fun precedenceFollowsSemVerChainAndIgnoresBuild() {
        val ordered = [
            "1.0.0-alpha",
            "1.0.0-alpha.1",
            "1.0.0-alpha.beta",
            "1.0.0-beta",
            "1.0.0-beta.2",
            "1.0.0-beta.11",
            "1.0.0-rc.1",
            "1.0.0",
            "1.0.1",
            "1.1.0",
            "2.0.0",
        ].map { SemVer.parse(it) }
        for (index in 0 ..< ordered.lastIndex) assertTrue(ordered[index] < ordered[index + 1])
        assertEquals(ordered, ordered.sorted())

        assertEquals(0, SemVer.parse("1.0.0+001").compareTo(SemVer.parse("1.0.0+002")))
        assertEquals(SemVer.parse("1.0.0+001"), SemVer.parse("1.0.0+002"))
        assertEquals(SemVer.parse("1.0.0+001").hashCode(), SemVer.parse("1.0.0+002").hashCode())
        assertTrue(SemVer.parse("1.0.0-99999999999999999999") > SemVer.parse("1.0.0-2"))
        assertTrue(SemVer.parse("1.0.0-a") > SemVer.parse("1.0.0-1"))
        assertEquals(1, SemVer.compare("2.0.0", "1.9.9"))
    }

    @Test
    fun caretRangesFollowLeftMostNonZeroRule() {
        val range = SemVer.parseRange("^1.2.3")
        assertTrue(SemVer.parse("1.2.3") in range)
        assertTrue(SemVer.parse("1.3.0") in range)
        assertTrue(SemVer.parse("1.9.9") in range)
        assertFalse(SemVer.parse("1.2.2") in range)
        assertFalse(SemVer.parse("2.0.0") in range)
        assertEquals(2, range.alternatives.single().size)

        val minor = SemVer.parseRange("^0.2.3")
        assertTrue("0.2.3" in minor)
        assertTrue("0.2.9" in minor)
        assertFalse("0.3.0" in minor)
        assertFalse("0.2.2" in minor)

        val patch = SemVer.parseRange("^0.0.3")
        assertTrue("0.0.3" in patch)
        assertFalse("0.0.4" in patch)

        assertTrue("0.0.9" in SemVer.parseRange("^0.0"))
        assertFalse("0.1.0" in SemVer.parseRange("^0.0"))
        assertTrue("0.9.0" in SemVer.parseRange("^0"))
        assertFalse("1.0.0" in SemVer.parseRange("^0"))
        assertTrue("1.2.0" in SemVer.parseRange("^1"))
        assertFalse("2.0.0" in SemVer.parseRange("^1"))
        assertTrue("1.9.9" in SemVer.parseRange("^1.2"))
        assertFalse("2.0.0" in SemVer.parseRange("^1.2"))
    }

    @Test
    fun tildeRangesAllowPatchButNotMinorChanges() {
        val range = SemVer.parseRange("~1.2.3")
        assertTrue("1.2.3" in range)
        assertTrue("1.2.99" in range)
        assertFalse("1.3.0" in range)
        assertFalse("1.2.2" in range)

        assertTrue("1.2.9" in SemVer.parseRange("~1.2"))
        assertFalse("1.3.0" in SemVer.parseRange("~1.2"))
        assertTrue("1.9.9" in SemVer.parseRange("~1"))
        assertFalse("2.0.0" in SemVer.parseRange("~1"))
        assertTrue("0.2.9" in SemVer.parseRange("~0.2.3"))
        assertFalse("0.3.0" in SemVer.parseRange("~0.2.3"))
        assertTrue("1.2.5" in SemVer.parseRange("~>1.2.3"))
    }

    @Test
    fun bareVersionsAndWildcardsBehaveAsXRanges() {
        assertTrue("1.2.3" in SemVer.parseRange("1.2.3"))
        assertFalse("1.2.4" in SemVer.parseRange("1.2.3"))
        assertTrue("1.2.3" in SemVer.parseRange("=1.2.3"))

        val minor = SemVer.parseRange("1.2")
        assertTrue("1.2.0" in minor)
        assertTrue("1.2.99" in minor)
        assertFalse("1.3.0" in minor)
        assertTrue("1.2.5" in SemVer.parseRange("1.2.x"))
        assertTrue("1.2.5" in SemVer.parseRange("=1.2"))
        assertFalse("1.3.0" in SemVer.parseRange("1.2.x"))

        val major = SemVer.parseRange("1")
        assertTrue("1.0.0" in major)
        assertTrue("1.9.9" in major)
        assertFalse("2.0.0" in major)
        assertTrue("1.4.0" in SemVer.parseRange("1.x"))
        assertTrue("1.4.0" in SemVer.parseRange("1.X"))

        val all = SemVer.parseRange("*")
        assertTrue("0.0.0" in all)
        assertTrue("99.1.2" in all)
        assertFalse("1.0.0-alpha" in all)
        assertTrue(all.test(SemVer.parse("1.0.0-alpha"), includePrerelease = true))
        assertEquals(1, VersionRange.All.alternatives.size)
        assertEquals([], VersionRange.All.alternatives.single())
        assertTrue("5.0.0" in VersionRange.All)
    }

    @Test
    fun comparatorsSupportSpacedOperatorsAndPartialBounds() {
        val range = SemVer.parseRange(">= 1.2.3 < 2.0.0")
        assertTrue("1.2.3" in range)
        assertTrue("1.9.9" in range)
        assertFalse("1.2.2" in range)
        assertFalse("2.0.0" in range)

        val greater = SemVer.parseRange(">1.2")
        assertTrue("1.3.0" in greater)
        assertFalse("1.2.99" in greater)
        assertTrue("1.2.4" in SemVer.parseRange(">1.2.3"))
        assertFalse("1.2.3" in SemVer.parseRange(">1.2.3"))
        assertTrue("2.0.0" in SemVer.parseRange(">1"))
        assertFalse("1.9.9" in SemVer.parseRange(">1"))

        val less = SemVer.parseRange("<1.2")
        assertTrue("1.1.9" in less)
        assertFalse("1.2.0" in less)
        assertFalse("1.2.0-alpha" in less)
        assertTrue("0.9.9" in SemVer.parseRange("<1"))
        assertFalse("1.0.0" in SemVer.parseRange("<1"))

        val lessEqual = SemVer.parseRange("<=1.2")
        assertTrue("1.2.99" in lessEqual)
        assertFalse("1.3.0" in lessEqual)
        assertTrue("1.2.3" in SemVer.parseRange("<=1.2.3"))
        assertFalse("1.2.4" in SemVer.parseRange("<=1.2.3"))

        assertTrue("1.2.0" in SemVer.parseRange(">=1.2"))
        assertFalse("1.1.9" in SemVer.parseRange(">=1.2"))
        assertFalse("1.0.0-alpha" in SemVer.parseRange(">*"))
        assertFalse("1.0.0-alpha" in SemVer.parseRange("<*"))
        assertTrue("9.9.9" in SemVer.parseRange(">=*"))
        assertTrue("9.9.9" in SemVer.parseRange("<=*"))
    }

    @Test
    fun hyphenRangesAreInclusiveAndHandlePartialUpperBounds() {
        val exact = SemVer.parseRange("1.2.3 - 2.3.4")
        assertTrue("1.2.3" in exact)
        assertTrue("2.3.4" in exact)
        assertFalse("1.2.2" in exact)
        assertFalse("2.3.5" in exact)

        val partial = SemVer.parseRange("1.2 - 2.3")
        assertTrue("1.2.0" in partial)
        assertTrue("2.3.99" in partial)
        assertFalse("1.1.9" in partial)
        assertFalse("2.4.0" in partial)

        val major = SemVer.parseRange("1 - 2")
        assertTrue("2.9.9" in major)
        assertFalse("3.0.0" in major)
        assertTrue("5.0.0" in SemVer.parseRange("1.2.3 - *"))
    }

    @Test
    fun unionsAndPrereleaseMatchingRules() {
        val union = SemVer.parseRange("^1.0.0 || ^2.0.0")
        assertTrue("1.5.0" in union)
        assertTrue("2.5.0" in union)
        assertFalse("3.0.0" in union)
        assertEquals(2, union.alternatives.size)

        val beta = SemVer.parseRange("^1.2.3-beta.2")
        assertTrue("1.2.3-beta.2" in beta)
        assertTrue("1.2.3-beta.3" in beta)
        assertFalse("1.2.3-alpha" in beta)
        assertFalse("1.2.4-beta.1" in beta)
        assertTrue(beta.test(SemVer.parse("1.2.4-beta.1"), includePrerelease = true))
        assertFalse("2.0.0-alpha" in beta)

        val mixed = SemVer.parseRange(">=1.2.3-beta.2 <2.0.0")
        assertTrue("1.2.3-beta.3" in mixed)
        assertFalse("1.2.4-alpha" in mixed)
        assertTrue(mixed.test(SemVer.parse("1.2.4-alpha"), includePrerelease = true))

        assertTrue("2.0.0-alpha" !in SemVer.parseRange(">1"))
        assertFalse(SemVer.satisfies("2.0.0-alpha", ">1"))
        assertFalse(SemVer.satisfies("1.0.0-alpha", "*"))
        assertTrue(SemVer.satisfies("1.0.0-alpha", "*", includePrerelease = true))
    }

    @Test
    fun rangesRoundTripAndRejectInvalidSyntax() {
        val samples = ["^1.2.3", "~0.2.3", "1.2.x", ">=1.0.0 <2.0.0", "1.2.3 - 2.3.4", "^1.0.0 || ~2.1.0", "*", ">=1.2.3-beta.1 <2.0.0"]
        for (sample in samples) {
            val range = SemVer.parseRange(sample)
            val reparsed = SemVer.parseRange(range.toString())
            assertEquals(range, reparsed, "Range round trip failed for '$sample'")
            val versions = ["0.0.0", "0.2.3", "0.3.0", "1.0.0", "1.2.3", "1.2.3-beta.1", "1.2.3-beta.2", "1.5.0", "2.0.0", "2.1.5", "2.3.4", "2.3.5"]
            for (text in versions) {
                val version = SemVer.parse(text)
                assertEquals(range.test(version), reparsed.test(version))
                assertEquals(range.test(version, true), reparsed.test(version, true))
            }
        }

        val errors = ["1.2.3 | 2.0.0", ">= 1.2.3 ||", "|| ^1.0.0", "1.2.3 -", "1.2.3 - 2.0.0 extra", "1.2.3 - 2.0.0 - 3.0.0", ">=1.2.3 <", "^", "~", "1..2", "x.1.0", "1.x.2", "1.2.3 - 2.3.4 || -", ">=1.2.3-alpha..1"]
        for (source in errors) assertFailsWith<SemVerParseException>("Expected failure for '$source'") { SemVer.parseRange(source) }
        assertNull(SemVer.tryParseRange("not a range"))
        assertTrue(SemVer.parseRange("   ").equals(VersionRange.All))

        val offset = assertFailsWith<SemVerParseException> { SemVer.parseRange("^1.2.3 || >=1.02.0") }
        assertEquals(14, offset.offset)
    }

    @Test
    fun versionRangeDirectConstructionAndContainsHelpers() {
        val comparator = VersionComparator(VersionOperator.GreaterOrEqual, SemVer.parse("1.0.0"))
        val range = VersionRange([[comparator]])
        assertTrue(range.contains(SemVer.parse("1.0.0")))
        assertFalse(range.test(SemVer.parse("0.9.9")))
        assertEquals(">=1.0.0", range.toString())
        assertEquals(">=1.0.0", comparator.toString())
        assertTrue(comparator.hasPrerelease == false)
        assertFailsWith<IllegalArgumentException> { VersionRange([]) }
        assertEquals(VersionRange.parse(">=1.0.0"), range)
        assertNull(VersionRange.tryParse("bad"))
    }
}
