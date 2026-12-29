package love.yinlin.foundation.text.semver

/**
 * SemVer 版本范围
 *
 * 每个候选元素是一组必须同时满足的比较器，元素之间为“或”关系。空比较器组表示通配
 *
 * 默认不匹配预发布版本，除非候选版本与同一比较器组内具有相同
 *
 * `major.minor.patch` 的预发布比较器匹配；传入 `includePrerelease = true` 可关闭该限制
 */
class VersionRange(alternatives: List<List<VersionComparator>>) {
    val alternatives: List<List<VersionComparator>> = alternatives.map { it.toList() }

    init {
        require(this.alternatives.isNotEmpty()) { "Version range must have at least one alternative" }
    }

    fun test(version: Version, includePrerelease: Boolean = false): Boolean {
        for (comparators in alternatives) {
            var matches = true

            for (comparator in comparators) {
                if (!comparator.test(version)) {
                    matches = false
                    break
                }
            }

            if (!matches) continue

            if (!includePrerelease && version.prerelease.isNotEmpty()) {
                var allowed = false
                for (comparator in comparators) {
                    if (comparator.matchesPrereleaseTuple(version)) {
                        allowed = true
                        break
                    }
                }
                if (!allowed) continue
            }
            return true
        }
        return false
    }

    operator fun contains(version: Version): Boolean = test(version)
    fun contains(version: Version, includePrerelease: Boolean): Boolean = test(version, includePrerelease)
    operator fun contains(version: String): Boolean = test(SemVer.parse(version))
    fun contains(version: String, includePrerelease: Boolean): Boolean = test(SemVer.parse(version), includePrerelease)

    override fun toString(): String = alternatives.joinToString(" || ") { comparators ->
        if (comparators.isEmpty()) "*" else comparators.joinToString(" ") { it.toString() }
    }

    override fun equals(other: Any?): Boolean = other is VersionRange && alternatives == other.alternatives
    override fun hashCode(): Int = alternatives.hashCode()

    companion {
        val All: VersionRange = VersionRange([[]])

        fun parse(source: String): VersionRange = SemVer.parseRange(source)
        fun tryParse(source: String): VersionRange? = SemVer.tryParseRange(source)
    }
}
