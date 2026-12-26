@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.foundation.digest

import kotlinx.cinterop.*
import love.yinlin.exception.throwClean
import platform.windows.*

internal class WindowsDigestSession(private val algorithmName: String, private val digestSize: Int) : DigestSession<ByteArray, ByteArray>() {
    private val algorithm = nativeHeap.alloc<BCRYPT_ALG_HANDLEVar>()
    private val hash = nativeHeap.alloc<BCRYPT_HASH_HANDLEVar>()
    private var hashObject: CPointer<UByteVar>? = null
    private var opened = false
    private var created = false
    private var released = false

    init {
        throwClean({
            checkStatus(BCryptOpenAlgorithmProvider(algorithm.ptr, algorithmName, null, 0u))
            opened = true

            val objectLength = memScoped {
                val length = alloc<ULONGVar>()
                val result = alloc<ULONGVar>()
                checkStatus(BCryptGetProperty(algorithm.value, "ObjectLength", length.ptr.reinterpret(), 4u, result.ptr, 0u))
                length.value.toInt()
            }

            val buffer = nativeHeap.allocArray<UByteVar>(objectLength)
            hashObject = buffer
            checkStatus(BCryptCreateHash(algorithm.value, hash.ptr, buffer, objectLength.toUInt(), null, 0u, 0u))
            created = true
        }, ::clear)
    }

    private fun checkStatus(status: Int) {
        if (status < 0) throw IllegalStateException("$algorithmName operation failed: 0x${status.toUInt().toString(16)}")
    }

    override fun sizeOf(data: ByteArray): Int = data.size

    override fun absorb(data: ByteArray, start: Int, end: Int) {
        if (start == end) return
        data.usePinned { pinned ->
            checkStatus(BCryptHashData(hash.value, pinned.addressOf(start).reinterpret(), (end - start).toUInt(), 0u))
        }
    }

    override fun result(): ByteArray {
        val result = ByteArray(digestSize)
        result.usePinned { pinned ->
            checkStatus(BCryptFinishHash(hash.value, pinned.addressOf(0).reinterpret(), digestSize.toUInt(), 0u))
        }
        return result
    }

    override fun clear() {
        if (released) return
        released = true

        if (created) BCryptDestroyHash(hash.value)
        if (opened) BCryptCloseAlgorithmProvider(algorithm.value, 0u)
        hashObject?.let { nativeHeap.free(it.rawValue) }
        nativeHeap.free(algorithm.rawPtr)
        nativeHeap.free(hash.rawPtr)
    }
}
