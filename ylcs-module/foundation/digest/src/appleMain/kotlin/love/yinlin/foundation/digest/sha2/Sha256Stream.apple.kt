@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.foundation.digest.sha2

import kotlinx.cinterop.*
import love.yinlin.exception.throwClean
import love.yinlin.foundation.digest.DigestSession
import platform.CoreCrypto.*

internal actual class Sha256Stream actual constructor(private val type: SHA2.BitType) : DigestSession<ByteArray, ByteArray>() {
    private val context = nativeHeap.alloc<CC_SHA256_CTX>()
    private var released = false

    init {
        require(type == SHA2.BitType.B224 || type == SHA2.BitType.B256)
        throwClean({
            val status = when (type) {
                SHA2.BitType.B224 -> CC_SHA224_Init(context.ptr)
                SHA2.BitType.B256 -> CC_SHA256_Init(context.ptr)
            }
            require(status == 1) { "CC_SHA-${type.bits} Init failed" }
        }, ::clear)
    }

    actual override fun sizeOf(data: ByteArray): Int = data.size

    actual override fun absorb(data: ByteArray, start: Int, end: Int) {
        if (start == end) return
        data.usePinned { pinned ->
            val status = when (type) {
                SHA2.BitType.B224 -> CC_SHA224_Update(context.ptr, pinned.addressOf(start), (end - start).toUInt())
                SHA2.BitType.B256 -> CC_SHA256_Update(context.ptr, pinned.addressOf(start), (end - start).toUInt())
                else -> error("Invalid SHA-2 type")
            }
            check(status == 1) { "CC_SHA-${type.bits} Update failed" }
        }
    }

    actual override fun result(): ByteArray {
        val result = ByteArray(type.bits / 8)
        result.usePinned { pinned ->
            val status = when (type) {
                SHA2.BitType.B224 -> CC_SHA224_Final(pinned.addressOf(0).reinterpret(), context.ptr)
                SHA2.BitType.B256 -> CC_SHA256_Final(pinned.addressOf(0).reinterpret(), context.ptr)
                else -> error("Invalid SHA-2 type")
            }
            check(status == 1) { "CC_SHA-${type.bits} Final failed" }
        }
        return result
    }

    actual override fun clear() {
        if (released) return
        released = true
        nativeHeap.free(context.rawPtr)
    }
}
