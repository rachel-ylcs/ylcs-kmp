@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.ktor.network.tls

import cnames.structs.rachel_tls
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.writeFully
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CValue
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.toKString
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.selects.select
import platform.harmony.tls.RACHEL_TLS_CLOSE
import platform.harmony.tls.RACHEL_TLS_FAILURE
import platform.harmony.tls.RACHEL_TLS_HANDSHAKE
import platform.harmony.tls.RACHEL_TLS_NEED_INPUT
import platform.harmony.tls.RACHEL_TLS_NEED_OUTPUT
import platform.harmony.tls.RACHEL_TLS_PEER_CLOSED
import platform.harmony.tls.RACHEL_TLS_READ
import platform.harmony.tls.RACHEL_TLS_WRITE
import platform.harmony.tls.rachel_tls_create
import platform.harmony.tls.rachel_tls_destroy
import platform.harmony.tls.rachel_tls_error_message
import platform.harmony.tls.rachel_tls_last_error
import platform.harmony.tls.rachel_tls_result
import platform.harmony.tls.rachel_tls_step
import platform.harmony.tls.rachel_tls_verify_flags

internal class HarmonyTlsSession(hostname: String, trustedCertificatesPem: String?) : AutoCloseable {
    private val handle: CPointer<rachel_tls> = memScoped {
        val error = alloc<IntVar>()
        rachel_tls_create(hostname, trustedCertificatesPem, error.ptr)
            ?: throw TlsException("Cannot initialize TLS for $hostname: ${tlsError(error.value)}")
    }

    private val wireOutput = ByteArray(18432)
    private val plaintext = ByteArray(TLS_CHUNK_SIZE)
    private var wireInput = ByteArray(0)
    private var wireOffset = 0
    private val hasWireInput get() = wireOffset < wireInput.size

    suspend fun handshake(input: ByteReadChannel, output: ByteWriteChannel) {
        while (true) {
            currentCoroutineContext().ensureActive()
            val result = step(RACHEL_TLS_HANDSHAKE, plaintext, 0, 0)
            val status = result.useContents { status }
            val size = result.useContents { output_used.toInt() }
            if (size > 0) {
                output.writeFully(wireOutput, 0, size)
                output.flush()
            }
            when (status) {
                0 -> return
                RACHEL_TLS_NEED_INPUT -> replaceWireInput(input.readTlsChunk() ?: throw TlsException("TLS handshake ended before a response"))
                RACHEL_TLS_NEED_OUTPUT -> continue
                else -> throw failure()
            }
        }
    }

    suspend fun exchange(
        encryptedInput: ReceiveChannel<ByteArray>,
        encryptedOutput: SendChannel<ByteArray>,
        applicationInput: ReceiveChannel<ByteArray>,
        applicationOutput: SendChannel<ByteArray>,
        socketClose: Deferred<Unit>
    ) {
        var applicationChunk = ByteArray(0)
        var applicationOffset = 0
        var pendingWire: ByteArray? = null
        var pendingPlain: ByteArray? = null
        var cipherEof = false
        var applicationEof = false
        var readAgain = true
        var preferRead = true
        var retryOperation: Int? = null
        var retryNeedsInput = false
        var closeSent = false
        var peerClosed = false
        var socketClosing = false

        while (true) {
            currentCoroutineContext().ensureActive()
            if (closeSent && (peerClosed || socketClosing) && pendingWire == null && pendingPlain == null) return
            if (socketClosing && retryNeedsInput && !hasWireInput && pendingWire == null) return
            val hasApplicationInput = applicationOffset < applicationChunk.size
            val canRead = !socketClosing && !peerClosed && pendingPlain == null && (hasWireInput || readAgain || cipherEof)
            val operation = when {
                pendingWire != null -> null
                retryOperation != null -> if (!retryNeedsInput || hasWireInput || cipherEof) retryOperation else null
                !closeSent && applicationEof && !hasApplicationInput -> RACHEL_TLS_CLOSE
                canRead && (preferRead || !hasApplicationInput) -> RACHEL_TLS_READ
                hasApplicationInput -> RACHEL_TLS_WRITE
                else -> null
            }

            if (operation != null) {
                val result = if (operation == RACHEL_TLS_WRITE) {
                    step(operation, applicationChunk, applicationOffset, applicationChunk.size - applicationOffset)
                }
                else step(operation, plaintext, 0, plaintext.size)
                val produced = result.useContents { output_used.toInt() }
                if (produced > 0) pendingWire = wireOutput.copyOf(produced)
                val status = result.useContents { status }
                retryOperation = null
                retryNeedsInput = false
                when {
                    status == RACHEL_TLS_FAILURE -> throw failure(operation)
                    status == RACHEL_TLS_PEER_CLOSED -> {
                        peerClosed = true
                        applicationEof = true
                        applicationOffset = applicationChunk.size
                    }
                    status == RACHEL_TLS_NEED_OUTPUT -> retryOperation = operation
                    status == RACHEL_TLS_NEED_INPUT -> {
                        if (cipherEof) throw TlsException("TLS connection ended without a close notification")
                        if (operation == RACHEL_TLS_READ) readAgain = false
                        else {
                            retryOperation = operation
                            retryNeedsInput = true
                        }
                    }
                    operation == RACHEL_TLS_READ -> {
                        pendingPlain = plaintext.copyOf(status)
                        readAgain = true
                        preferRead = false
                    }
                    operation == RACHEL_TLS_WRITE -> {
                        if (status == 0) throw TlsException("TLS write stopped making progress")
                        applicationOffset += status
                        preferRead = true
                    }
                    else -> closeSent = true
                }
                continue
            }

            select<Unit> {
                if (!socketClosing) socketClose.onAwait {
                    socketClosing = true
                    pendingPlain = null
                }
                pendingWire?.let { bytes -> encryptedOutput.onSend(bytes) { pendingWire = null } }
                pendingPlain?.let { bytes -> applicationOutput.onSend(bytes) { pendingPlain = null } }
                if (!peerClosed && !hasWireInput && !cipherEof) encryptedInput.onReceiveCatching { value ->
                    value.exceptionOrNull()?.let { throw it }
                    val bytes = value.getOrNull()
                    if (bytes == null) cipherEof = true else replaceWireInput(bytes)
                }
                if (!applicationEof && !hasApplicationInput) applicationInput.onReceiveCatching { value ->
                    value.exceptionOrNull()?.let { throw it }
                    val bytes = value.getOrNull()
                    if (bytes == null) applicationEof = true
                    else {
                        applicationChunk = bytes
                        applicationOffset = 0
                    }
                }
            }
        }
    }

    private fun replaceWireInput(bytes: ByteArray) {
        check(!hasWireInput) { "TLS requested input before consuming the current block" }
        wireInput = bytes
        wireOffset = 0
    }

    private fun step(operation: Int, clear: ByteArray, offset: Int, length: Int): CValue<rachel_tls_result> {
        val result = wireInput.usePinned { input ->
            wireOutput.usePinned { output ->
                clear.usePinned { app ->
                    rachel_tls_step(handle, operation,
                        if (hasWireInput) input.addressOf(wireOffset).reinterpret() else null,
                        (wireInput.size - wireOffset).toULong(), output.addressOf(0).reinterpret(), wireOutput.size.toULong(),
                        if (length > 0) app.addressOf(offset).reinterpret() else null, length.toULong())
                }
            }
        }
        wireOffset += result.useContents { input_used.toInt() }
        return result
    }

    private fun failure(operation: Int = RACHEL_TLS_HANDSHAKE): TlsException {
        val flags = rachel_tls_verify_flags(handle)
        val description = tlsError(rachel_tls_last_error(handle))
        return if (flags != 0u && flags != UInt.MAX_VALUE) TlsPeerUnverifiedException("$description (verification flags 0x${flags.toString(16)})")
        else TlsException("TLS operation $operation failed: $description")
    }

    override fun close() {
        rachel_tls_destroy(handle)
    }
}

internal const val TLS_CHUNK_SIZE = 16384

internal suspend fun ByteReadChannel.readTlsChunk(): ByteArray? {
    val buffer = ByteArray(TLS_CHUNK_SIZE)
    while (true) {
        currentCoroutineContext().ensureActive()
        val count = readAvailable(buffer)
        if (count > 0) return if (count == buffer.size) buffer else buffer.copyOf(count)
        if (count < 0) {
            closedCause?.let { throw it }
            return null
        }
    }
}

private fun tlsError(error: Int): String = memScoped {
    val buffer = allocArray<ByteVar>(192)
    rachel_tls_error_message(error, buffer, 192uL)
    buffer.toKString()
}
