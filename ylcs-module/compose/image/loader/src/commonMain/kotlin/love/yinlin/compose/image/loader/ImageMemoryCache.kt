package love.yinlin.compose.image.loader

internal class ImageMemoryCache(private val maxBytes: Long, private val maxDecodePixels: Long) {
    private val entries = LinkedHashMap<String, ImageMemoryCacheEntry>()
    private val groups = mutableMapOf<String, MutableSet<String>>()
    private var mostRecent: String? = null
    var size: Long = 0L
        private set

    fun get(key: String, group: String, request: ImageRequest): ImageResult? {
        var selected = key
        var entry = entries[key]

        if (entry == null) {
            for (candidate in groups[group] ?: return null) {
                val cached = entries[candidate] ?: continue
                if (request.canReuse(cached.result, maxDecodePixels) && (entry == null || cached.result.byteCount < entry.result.byteCount)) {
                    selected = candidate
                    entry = cached
                }
            }
        }

        val found = entry ?: return null
        if (mostRecent != selected) {
            entries.remove(selected)
            entries[selected] = found
            mostRecent = selected
        }

        return found.result
    }

    private fun remove(key: String) {
        (val group, val result) = entries.remove(key) ?: return

        if (mostRecent == key) mostRecent = null
        size -= result.byteCount

        groups[group]?.let {
            it.remove(key)
            if (it.isEmpty()) groups.remove(group)
        }
    }

    fun put(key: String, group: String, result: ImageResult) {
        remove(key)

        if (result.byteCount > maxBytes) return

        entries[key] = ImageMemoryCacheEntry(group, result)
        mostRecent = key
        groups.getOrPut(group) { [] }.add(key)
        size += result.byteCount

        while (size > maxBytes) {
            val eldest = entries.entries.first()
            remove(eldest.key)
        }
    }

    fun clear() {
        entries.clear()
        groups.clear()
        mostRecent = null
        size = 0L
    }
}
