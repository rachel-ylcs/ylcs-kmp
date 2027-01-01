package love.yinlin.compose.image.loader

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ImageFormat
import love.yinlin.compose.image.core.ImageFormatGroup
import love.yinlin.compose.image.core.ImageProbe

@Stable
internal class ImageFormatRegistry(formats: List<ImageFormat>) {
    private val groups: List<Pair<ImageFormatGroup, List<ImageFormat>>>
    private val outsideGroups: List<ImageFormat>

    init {
        val registered = buildList {
            for (format in formats) {
                if (none { it == format }) add(format)
            }
        }

        val roots = registered.filterIsInstance<ImageFormatGroup>()
        val memberships = registered.map { format ->
            format.detectionGroups.also { memberships ->
                for (group in memberships) {
                    require(roots.any { it === group }) { "Unregistered image format group $group for $format" }
                }
            }
        }
        val membersByGroup = roots.map { root ->
            registered.filterIndexed { index, format -> format === root || memberships[index].any { it === root } }
        }
        val fallback = registered.filter { it.detectOutsideGroups }
        val buckets = membersByGroup.toMutableList().apply { add(fallback) }

        for (format in registered) {
            for (target in format.detectBefore) {
                require(registered.none { it === target } || buckets.any { members ->
                    members.any { it === format } && members.any { it === target }
                }) { "Image format priority requires a shared group: $format before $target" }
            }
        }

        groups = roots.mapIndexed { index, root -> root to order(membersByGroup[index]) }
        outsideGroups = order(fallback)
    }

    private fun order(formats: List<ImageFormat>): List<ImageFormat> {
        val higherPriority: List<MutableList<Int>> = List(formats.size) { [] }

        for (index in formats.indices) {
            for (target in formats[index].detectBefore) {
                val targetIndex = formats.indexOfFirst { it === target }
                if (targetIndex >= 0) higherPriority[targetIndex].add(index)
            }
        }

        return buildList {
            val visiting = BooleanArray(formats.size)
            val visited = BooleanArray(formats.size)

            fun visit(index: Int) {
                if (visited[index]) return
                val format = formats[index]
                require(!visiting[index]) { "Cyclic image format detection priority at $format" }

                visiting[index] = true
                for (higher in higherPriority[index]) visit(higher)
                visiting[index] = false
                visited[index] = true
                add(format)
            }

            for (index in formats.indices) visit(index)
        }
    }

    suspend fun detect(probe: ImageProbe): ImageFormat? {
        for ([root, members] in groups) {
            if (root.detect(probe)) return members.first { it === root || it.detect(probe) }
        }

        return outsideGroups.firstOrNull { it.detect(probe) }
    }
}
