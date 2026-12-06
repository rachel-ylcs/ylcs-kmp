package love.yinlin.adaptation

import org.gradle.api.GradleException
import org.gradle.api.artifacts.component.ModuleComponentSelector
import java.math.BigInteger

fun ModuleComponentSelector.requireHarmonyMavenVersion(selected: String) {
    val constraint = versionConstraint
    val requested = constraint.requiredVersion.ifEmpty { constraint.preferredVersion }
    val strict = constraint.strictVersion
    val rejected = constraint.rejectedVersions
    val numeric = Regex("[0-9]+(?:\\.[0-9]+)*")
    val compatible = requested.isEmpty() || requested == selected ||
        (requested.length <= 128 && selected.length <= 128 && numeric.matches(requested) && numeric.matches(selected) &&
            compareHarmonyVersions(requested, selected) <= 0)
    if (!compatible || (strict.isNotEmpty() && strict != selected) || rejected.any { it == selected || !numeric.matches(it) }) {
        throw GradleException("OpenHarmony Bridge: $displayName conflicts with the published port for upstream $selected. Use a matching port or register a local adaptation.")
    }
}

private fun compareHarmonyVersions(requested: String, selected: String): Int {
    val left = requested.split('.').map(::BigInteger)
    val right = selected.split('.').map(::BigInteger)
    for (index in 0..<maxOf(left.size, right.size)) {
        val comparison = (left.getOrNull(index) ?: BigInteger.ZERO).compareTo(right.getOrNull(index) ?: BigInteger.ZERO)
        if (comparison != 0) return comparison
    }
    return 0
}
