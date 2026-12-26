@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import love.yinlin.exception.cleaning
import platform.harmony.crypto.*

class CryptoDigest(algorithm: String) : AutoCloseable {
    private var context: HarmonyCryptoDigestHandle? = memScoped {
        val pointer = alloc<HarmonyCryptoDigestHandleVar>()
        val status = OH_CryptoDigest_Create(algorithm, pointer.ptr)
        check(status == CRYPTO_SUCCESS) { "OH_CryptoDigest_Create($algorithm) failed: $status" }
        checkNotNull(pointer.value) { "OH_CryptoDigest_Create($algorithm) returned no context" }
    }

    fun update(data: ByteArray, start: Int = 0, end: Int = data.size) {
        val native = checkNotNull(context) { "CryptoDigest is closed" }
        require(start in 0 .. end && end <= data.size) { "Invalid range [$start, $end) for array of size ${data.size}" }
        if (start == end) return

        data.usePinned { pinned ->
            memScoped {
                val blob = alloc<Crypto_DataBlob>()
                blob.data = pinned.addressOf(start).reinterpret()
                blob.len = (end - start).toULong()
                val status = OH_CryptoDigest_Update(native, blob.ptr)
                check(status == CRYPTO_SUCCESS) { "OH_CryptoDigest_Update failed: $status" }
            }
        }
    }

    fun finish(): ByteArray {
        val native = checkNotNull(context) { "CryptoDigest is closed" }
        context = null

        cleaning({
            return memScoped {
                val blob = alloc<Crypto_DataBlob>()
                blob.data = null
                blob.len = 0u
                val status = OH_CryptoDigest_Final(native, blob.ptr)
                check(status == CRYPTO_SUCCESS) { "OH_CryptoDigest_Final failed: $status" }
                try {
                    val data = checkNotNull(blob.data) { "OH_CryptoDigest_Final returned no data" }
                    data.readBytes(blob.len.toInt())
                }
                finally {
                    OH_Crypto_FreeDataBlob(blob.ptr)
                }
            }
        }) {
            OH_DigestCrypto_Destroy(native)
        }
    }

    override fun close() {
        val native = context ?: return
        context = null
        OH_DigestCrypto_Destroy(native)
    }
}
