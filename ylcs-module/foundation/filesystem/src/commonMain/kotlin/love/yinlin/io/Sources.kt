package love.yinlin.io

import kotlinx.io.RawSource
import love.yinlin.extension.catchingNull
import love.yinlin.extension.throwSuppressed
import love.yinlin.extension.then
import love.yinlin.extension.throwAggregationSuppressed

class Sources<S : RawSource>(private val sources: MutableList<S> = []) : AutoCloseable, MutableList<S> by sources {
    override fun close() {
        throwAggregationSuppressed(sources) { it.close() }
    }
}

inline fun <T, S : RawSource> Collection<T>.safeToSources(block: (T) -> S?): Sources<S>? = catchingNull {
    val sources = Sources<S>()
    throwSuppressed({
        for (item in this) block(item)?.then { sources += it }
        sources
    }) {
        sources.close()
    }
}
