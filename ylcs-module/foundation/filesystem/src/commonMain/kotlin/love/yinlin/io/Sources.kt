package love.yinlin.io

import kotlinx.io.RawSource
import kotlinx.io.Source
import kotlinx.io.buffered
import love.yinlin.coroutines.Coroutines
import love.yinlin.coroutines.IOCoroutine
import love.yinlin.extension.catchingNull
import love.yinlin.extension.throwAggregationSuppressed
import love.yinlin.extension.throwSuppressed
import love.yinlin.fs.File

class Sources<S : RawSource>(private val sources: MutableList<S> = []) : AutoCloseable, MutableList<S> by sources {
    companion object {
        inline fun <T, S : RawSource> convertSync(items: Iterable<T>, crossinline block: (T) -> S?): Sources<S>? = catchingNull {
            val sources = Sources<S>()
            throwSuppressed({
                for (item in items) {
                    val source = block(item) ?: continue
                    sources += source
                }
                sources
            }, sources::close)
        }

        suspend inline fun <T, S : RawSource> convert(items: Iterable<T>, crossinline block: suspend (T) -> S?): Sources<S>? = catchingNull {
            val sources = Sources<S>()
            throwSuppressed({
                for (item in items) {
                    val source = block(item) ?: continue
                    sources += source
                }
                sources
            }, sources::close)
        }

        fun convertRawFilesSync(items: Iterable<File>): Sources<RawSource>? = convertSync(items) { it.rawSourceSync() }

        fun convertFilesSync(items: Iterable<File>): Sources<Source>? = convertSync(items) { it.rawSourceSync().buffered() }

        @IOCoroutine
        suspend fun convertRawFiles(items: Iterable<File>): Sources<RawSource>? = Coroutines.io {
            convert(items) { it.rawSource() }
        }

        @IOCoroutine
        suspend fun convertFiles(items: Iterable<File>): Sources<Source>? = Coroutines.io {
            convert(items) { it.rawSource().buffered() }
        }
    }

    override fun close() {
        throwAggregationSuppressed(sources) { it.close() }
    }
}
