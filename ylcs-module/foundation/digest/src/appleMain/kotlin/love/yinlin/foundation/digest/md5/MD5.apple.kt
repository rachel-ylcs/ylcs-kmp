@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.foundation.digest.md5

import kotlinx.cinterop.*
import love.yinlin.exception.throwClean
import love.yinlin.foundation.digest.ByteDigest
import love.yinlin.foundation.digest.DigestSession
import love.yinlin.foundation.digest.IncrementalDigest
import love.yinlin.io.IncrementalSession
import platform.CoreCrypto.*

actual class MD5 actual constructor(private val half: Boolean) : ByteDigest(), IncrementalDigest<ByteArray, ByteArray> {
    actual constructor() : this(false)

    private class Session(private val half: Boolean) : DigestSession<ByteArray, ByteArray>() {
        private val context = nativeHeap.alloc<CC_MD5_CTX>()
        private var released = false

        init {
            throwClean({
                require(CC_MD5_Init(context.ptr) == 1) { "CC_MD5_Init failed" }
            }, ::clear)
        }

        override fun sizeOf(data: ByteArray): Int = data.size

        override fun absorb(data: ByteArray, start: Int, end: Int) {
            if (start == end) return
            data.usePinned { pinned ->
                CC_MD5_Update(context.ptr, pinned.addressOf(start), (end - start).toUInt())
            }
        }

        override fun result(): ByteArray {
            val result = ByteArray(16)
            result.usePinned { pinned ->
                CC_MD5_Final(pinned.addressOf(0).reinterpret(), context.ptr)
            }
            return if (half) result.copyOfRange(4, 12) else result
        }

        override fun clear() {
            if (released) return
            released = true
            nativeHeap.free(context.rawPtr)
        }
    }

    actual override fun newDigest(): IncrementalSession<ByteArray, ByteArray> = Session(half)

    actual override fun encode(data: ByteArray): ByteArray = newDigest().use {
        it.update(data, 0, data.size)
        it.finish()
    }
}
