package love.yinlin.benchmark.text

import kotlinx.benchmark.*
import love.yinlin.foundation.text.semver.SemVer
import love.yinlin.foundation.text.semver.Version
import love.yinlin.foundation.text.semver.VersionRange

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class SemVerBenchmark {
    companion {
        const val RANGE_TEXT = "^1.2.0 || >=2.0.0 <3.0.0"
    }

    private val texts: List<String> = List(256) { index -> "1.${index % 16}.${index % 7}-beta.${index % 9}+build.${index % 5}" }
    private var versions: List<Version> = []
    private var range: VersionRange = VersionRange.All

    @Setup
    open fun prepare() {
        versions = texts.map { SemVer.parse(it) }
        range = SemVer.parseRange(RANGE_TEXT)
    }

    @Benchmark
    open fun parseVersions(): Int = texts.sumOf { SemVer.parse(it).major }

    @Benchmark
    open fun compareVersions(): Int = versions.zipWithNext().count { (left, right) -> left < right }

    @Benchmark
    open fun parseRange(): Int = SemVer.parseRange(RANGE_TEXT).alternatives.size

    @Benchmark
    open fun testRange(): Int = versions.count { range.test(it) }
}
