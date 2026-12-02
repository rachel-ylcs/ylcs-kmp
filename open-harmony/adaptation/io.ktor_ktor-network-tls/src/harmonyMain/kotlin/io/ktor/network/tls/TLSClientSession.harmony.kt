package io.ktor.network.tls

import io.ktor.network.sockets.InetSocketAddress
import io.ktor.network.sockets.Socket
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.ReaderJob
import io.ktor.utils.io.WriterJob
import io.ktor.utils.io.reader
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writer
import kotlinx.atomicfu.atomic
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

internal actual suspend fun openTLSSession(
    socket: Socket,
    input: ByteReadChannel,
    output: ByteWriteChannel,
    config: TLSConfig,
    context: CoroutineContext
): Socket {
    val hostname = config.serverName ?: (socket.remoteAddress as? InetSocketAddress)?.hostname
        ?: throw TlsException("TLS requires a peer hostname or IP address")
    if (hostname.isBlank() || '\u0000' in hostname) throw TlsException("Invalid TLS peer hostname")
    if (config.trustedCertificatesPem?.contains('\u0000') == true) throw TlsException("Invalid TLS trust bundle")
    val session = HarmonyTlsSession(hostname, config.trustedCertificatesPem)
    try {
        session.handshake(input, output)
        return HarmonyTlsSocket(socket, session, context, input, output)
    }
    catch (cause: Throwable) {
        session.close()
        throw cause
    }
}

private class HarmonyTlsSocket(
    private val socket: Socket,
    session: HarmonyTlsSession,
    context: CoroutineContext,
    input: ByteReadChannel,
    output: ByteWriteChannel
) : Socket by socket {
    private val lifetime = SupervisorJob(context[Job])
    override val socketContext: Job get() = lifetime
    override val coroutineContext: CoroutineContext = context + lifetime

    private val applicationInput = Channel<ByteArray>(1)
    private val applicationOutput = Channel<ByteArray>(1)
    private val closeRequested = CompletableDeferred<Unit>()
    private val readerAttached = atomic(false)
    private val writeChannel = atomic<ByteChannel?>(null)
    private val closed = atomic(false)

    init {
        launch(start = CoroutineStart.UNDISPATCHED) {
            var failure: Throwable? = null
            try {
                coroutineScope {
                    val wireIn = Channel<ByteArray>(1)
                    val wireOut = Channel<ByteArray>(1)
                    val readWire = launch {
                        try {
                            while (true) wireIn.send(input.readTlsChunk() ?: break)
                        }
                        finally {
                            wireIn.close()
                        }
                    }
                    val writeWire = launch { copyTlsChunks(wireOut, output) }
                    try {
                        session.exchange(wireIn, wireOut, applicationInput, applicationOutput, closeRequested)
                    }
                    finally {
                        readWire.cancel()
                        wireOut.close()
                    }
                    writeWire.join()
                }
            }
            catch (cause: Throwable) {
                failure = cause
            }
            finally {
                closed.value = true
                writeChannel.value?.cancel(failure)
                applicationOutput.close(failure)
                applicationInput.cancel()
                session.close()
                socket.close()
                lifetime.complete()
            }
        }
    }

    override fun attachForReading(channel: ByteChannel): WriterJob {
        check(readerAttached.compareAndSet(expect = false, update = true)) { "TLS read channel is already attached" }
        return writer(channel = channel) {
            try {
                copyTlsChunks(applicationOutput, this.channel)
            }
            finally {
                close()
            }
        }
    }

    override fun attachForWriting(channel: ByteChannel): ReaderJob {
        check(writeChannel.compareAndSet(expect = null, update = channel)) { "TLS write channel is already attached" }
        if (closed.value) channel.cancel(null)
        return reader(EmptyCoroutineContext, channel) {
            try {
                while (true) applicationInput.send(this.channel.readTlsChunk() ?: break)
            }
            finally {
                applicationInput.close()
            }
        }
    }

    override fun close() {
        applicationInput.close()
        closeRequested.complete(Unit)
    }

    override fun dispose() = close()
}

private suspend fun copyTlsChunks(chunks: Channel<ByteArray>, output: ByteWriteChannel) {
    for (chunk in chunks) {
        output.writeFully(chunk)
        output.flush()
    }
}
