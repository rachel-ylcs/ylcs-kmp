@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.uri

import kotlinx.cinterop.*
import kotlinx.coroutines.yield
import kotlinx.io.*
import love.yinlin.coroutines.Coroutines
import love.yinlin.extension.catching
import love.yinlin.foundation.HarmonyAbilityContext
import love.yinlin.foundation.HarmonyNapi
import platform.harmony.posix.*

/** A system URI opened with the permissions of the supplied UIAbility. */
class HarmonyFileUri(private val ability: HarmonyAbilityContext, override val path: String) : ImplicitUri {
    private suspend fun <T : AutoCloseable> open(write: Boolean, wrap: (Int) -> T): T {
        var descriptor = -1
        try {
            Coroutines.main {
                yield()
                ability.withContext { env, _ ->
                    val js = HarmonyNapi(env)
                    val fs = js.module("@ohos.file.fs")
                    val modes = js.property(fs, "OpenMode")
                    val mode = if (write) js.readInt(js.property(modes, "READ_WRITE")) or js.readInt(js.property(modes, "TRUNC"))
                    else js.readInt(js.property(modes, "READ_ONLY"))
                    val file = js.call(fs, "openSync", js.string(path), js.number(mode))
                    try {
                        val original = js.readInt(js.property(file, "fd"))
                        descriptor = fcntl(original, F_DUPFD_CLOEXEC, 0)
                        if (descriptor < 0) throw IOException("Cannot duplicate the OpenHarmony file descriptor: errno=${posixErrno()}")
                    }
                    finally {
                        js.call(fs, "closeSync", file)
                    }
                }
            }
            val result = wrap(descriptor)
            descriptor = -1
            return result
        }
        finally {
            if (descriptor >= 0) close(descriptor)
        }
    }

    suspend fun source(): Source = open(false) { HarmonyFileSource(it).buffered() }
    suspend fun sink(): Sink = open(true) { HarmonyFileSink(it).buffered() }

    override suspend fun <R> read(block: suspend (Source) -> R): R = source().use { block(it) }
    override suspend fun write(block: suspend (Sink) -> Unit) = sink().use { block(it) }

    suspend fun delete() {
        Coroutines.main {
            catching {
                ability.withContext { env, _ ->
                    val js = HarmonyNapi(env)
                    js.call(js.module("@ohos.file.fs"), "unlinkSync", js.string(path))
                }
            }
        }
    }
}

private class HarmonyFileSource(private var fd: Int) : RawSource {
    private val bytes = ByteArray(8192)

    override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
        check(fd >= 0) { "Source is closed" }
        require(byteCount >= 0L)
        if (byteCount == 0L) return 0L
        val wanted = minOf(byteCount, bytes.size.toLong()).toULong()
        while (true) {
            val count = bytes.usePinned { read(fd, it.addressOf(0), wanted) }
            if (count > 0) {
                sink.write(bytes, 0, count.toInt())
                return count
            }
            if (count == 0L) return -1L
            val error = posixErrno()
            if (error != EINTR) throw IOException("Cannot read the OpenHarmony file: errno=$error")
        }
    }

    override fun close() {
        val descriptor = fd
        fd = -1
        if (descriptor >= 0) platform.harmony.posix.close(descriptor)
    }
}

private class HarmonyFileSink(private var fd: Int) : RawSink {
    override fun write(source: Buffer, byteCount: Long) {
        check(fd >= 0) { "Sink is closed" }
        require(byteCount in 0L .. source.size)
        var remaining = byteCount
        while (remaining > 0L) {
            val bytes = source.readByteArray(minOf(remaining, 8192L).toInt())
            bytes.usePinned { pinned ->
                var offset = 0
                while (offset < bytes.size) {
                    val count = platform.harmony.posix.write(fd, pinned.addressOf(offset), (bytes.size - offset).toULong())
                    if (count > 0) offset += count.toInt()
                    else {
                        val error = posixErrno()
                        if (count == 0L || error != EINTR) throw IOException("Cannot write the OpenHarmony file: errno=$error")
                    }
                }
            }
            remaining -= bytes.size
        }
    }

    override fun flush() {
        check(fd >= 0) { "Sink is closed" }
    }

    override fun close() {
        val descriptor = fd
        fd = -1
        if (descriptor >= 0 && platform.harmony.posix.close(descriptor) != 0) throw IOException("Cannot close the OpenHarmony file: errno=${posixErrno()}")
    }
}
