package love.yinlin.foundation.http.compression

import io.ktor.util.ContentEncoder
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.invokeOnCompletion
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.reader
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import love.yinlin.foundation.compression.IncrementalCompressionCodec
import kotlin.coroutines.CoroutineContext

// Kotlin Native 上 ktor 暂不支持 gzip 和 zlib 压缩
internal class NativeContentEncoder(override val name: String, private val codec: IncrementalCompressionCodec) : ContentEncoder {
    override fun encode(source: ByteReadChannel, coroutineContext: CoroutineContext): ByteReadChannel = transform(source, coroutineContext, true)

    override fun decode(source: ByteReadChannel, coroutineContext: CoroutineContext): ByteReadChannel = transform(source, coroutineContext, false)

    private fun transform(source: ByteReadChannel, context: CoroutineContext, encode: Boolean): ByteReadChannel {
        val writer = CoroutineScope(context).writer {
            transfer(source, channel, encode)
        }

        writer.invokeOnCompletion { failure ->
            source.cancel(failure)
        }

        return object : ByteReadChannel by writer.channel {
            override fun cancel(cause: Throwable?) {
                source.cancel(cause)
                writer.channel.cancel(cause)
                writer.job.cancel(CancellationException("HTTP content transformation cancelled", cause))
            }
        }
    }

    private suspend fun transfer(source: ByteReadChannel, target: ByteWriteChannel, encode: Boolean) {
        // 解压时限制每次输入的大小，写出该批结果后再继续读取。
        val chunk = ByteArray(if (encode) 8192 else 1024)
        val output = Buffer()
        val session = if (encode) codec.newCompressor(output) else codec.newDecompressor(output)
        session.use {
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = source.readAvailable(chunk, 0, chunk.size)
                if (count < 0) break
                if (count == 0) continue
                it.update(chunk, 0, count)
                if (output.size > 0) target.writeFully(output.readByteArray())
            }
            it.finish()
            if (output.size > 0) target.writeFully(output.readByteArray())
        }
    }

    override fun encode(source: ByteWriteChannel, coroutineContext: CoroutineContext): ByteWriteChannel {
        val reader = CoroutineScope(coroutineContext).reader {
            try {
                transfer(channel, source, encode = true)
                source.flushAndClose()
            }
            catch (failure: Throwable) {
                source.cancel(failure)
                throw failure
            }
        }

        reader.invokeOnCompletion { failure ->
            if (failure != null) source.cancel(failure)
        }

        return object : ByteWriteChannel by reader.channel {
            override fun cancel(cause: Throwable?) {
                source.cancel(cause)
                reader.channel.cancel(cause)
                reader.job.cancel(CancellationException("HTTP content encoding cancelled", cause))
            }
        }
    }
}
