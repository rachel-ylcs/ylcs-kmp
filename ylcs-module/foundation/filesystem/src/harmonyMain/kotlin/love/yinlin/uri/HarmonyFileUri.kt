package love.yinlin.uri

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.yield
import kotlinx.io.Sink
import kotlinx.io.Source
import kotlinx.io.buffered
import love.yinlin.coroutines.Coroutines
import love.yinlin.extension.catching
import love.yinlin.extension.cleaning
import love.yinlin.foundation.PlatformContextProvider
import platform.harmony.file.UriOpenMode
import platform.harmony.file.deleteUri
import platform.harmony.file.openUri
import platform.harmony.posix.close

@OptIn(ExperimentalForeignApi::class)
class HarmonyFileUri(private val provider: PlatformContextProvider, private val binding: Long, override val path: String) : ImplicitUri {
    private suspend fun <T : AutoCloseable> open(mode: UriOpenMode, wrap: (Int) -> T): T {
        var descriptor = -1
        return cleaning({
            Coroutines.main {
                yield()

                provider.withAbilityContext(binding) {
                    descriptor = openUri(path, mode)
                }
            }
            val result = wrap(descriptor)
            descriptor = -1
            result
        }) {
            if (descriptor >= 0) close(descriptor)
        }
    }

    suspend fun source(): Source = open(UriOpenMode.ReadOnly) { HarmonyFileSource(it).buffered() }
    suspend fun sink(): Sink = open(UriOpenMode.ReadWriteTruncate) { HarmonyFileSink(it).buffered() }

    override suspend fun <R> read(block: suspend (Source) -> R): R = source().use { block(it) }
    override suspend fun write(block: suspend (Sink) -> Unit) = sink().use { block(it) }

    suspend fun delete() {
        Coroutines.main {
            catching {
                provider.withAbilityContext(binding) {
                    deleteUri(path)
                }
            }
        }
    }
}
