package love.yinlin.harmony.verification

import io.ktor.util.ContentEncoder
import io.ktor.util.DeflateEncoder
import io.ktor.util.GZipEncoder
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.ClosedByteChannelException
import io.ktor.utils.io.readByte
import io.ktor.utils.io.readRemaining
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.io.EOFException
import kotlinx.io.IOException
import kotlinx.io.readByteArray
import kotlin.io.encoding.Base64
import kotlin.random.Random
import kotlin.test.assertFailsWith

internal suspend fun CoroutineScope.verifyKtorCompression() {
    val payload = "鸿蒙原生网络".repeat(2_000).encodeToByteArray() + Random(42).nextBytes(48 * 1024)
    val encoders: List<ContentEncoder> = [GZipEncoder, DeflateEncoder]
    for (encoder in encoders) {
        val encoded = encoder.encode(ByteReadChannel(payload), coroutineContext).readRemaining().readByteArray()
        check(encoded.size < payload.size) { "${encoder.name} did not compress the payload" }
        val decoded = encoder.decode(ByteReadChannel(encoded), coroutineContext).readRemaining().readByteArray()
        check(decoded.contentEquals(payload)) { "${encoder.name} did not preserve the payload" }

        val destination = ByteChannel(autoFlush = true)
        val readBack = async { encoder.decode(destination, coroutineContext).readRemaining().readByteArray() }
        val sink = encoder.encode(destination as ByteWriteChannel, coroutineContext)
        sink.writeFully(payload)
        sink.flushAndClose()
        destination.flushAndClose()
        check(readBack.await().contentEquals(payload)) { "${encoder.name} write channel did not preserve the payload" }
    }

    val twoMembers = Base64.decode("H4sIAAAAAAAC/6tWyk0tLk5MT1WyUnq5Y/+LSTMByoz/XRIAAAAfiwgAAAAAAAL/e9o3//mU+c/3Tny+e45SLQBsTxb+DgAAAA==")
    val joined = GZipEncoder.decode(ByteReadChannel(twoMembers), coroutineContext).readRemaining().readByteArray()
    check(joined.decodeToString() == """{"message":"鸿蒙原生网络"}""") { "Concatenated gzip members were not decoded" }
    val incomplete = assertFailsWith<ClosedByteChannelException> {
        GZipEncoder.decode(ByteReadChannel(twoMembers.copyOf(twoMembers.size - 1)), coroutineContext).readRemaining()
    }
    check(incomplete.cause is EOFException) { "Truncated gzip did not report a premature end" }
    val corrupted = twoMembers.copyOf().apply { this[size - 8] = (this[size - 8].toInt() xor 1).toByte() }
    val invalid = assertFailsWith<ClosedByteChannelException> {
        GZipEncoder.decode(ByteReadChannel(corrupted), coroutineContext).readRemaining()
    }
    check(invalid.cause is IOException && invalid.cause !is EOFException) { "Gzip accepted a damaged checksum" }

    val liveInput = ByteChannel(autoFlush = true)
    val output = GZipEncoder.decode(GZipEncoder.encode(liveInput as ByteReadChannel, coroutineContext), coroutineContext)
    liveInput.writeFully(payload, 0, 8)
    check(output.readByte() == payload[0]) { "Gzip blocked output before the input stream closed" }
    liveInput.flushAndClose()
    check(output.readRemaining().readByteArray().contentEquals(payload.copyOfRange(1, 8)))

    val pending = ByteChannel()
    val cancelled = GZipEncoder.decode(pending, coroutineContext)
    cancelled.cancel(CancellationException("Compression probe cancelled"))
    check(pending.closedCause is CancellationException) { "Cancelling the decoder left the input channel open" }
}
