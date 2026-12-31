@file:OptIn(ExperimentalForeignApi::class)

package love.yinlin.foundation.cryptography.aes

import kotlinx.cinterop.*
import cnames.structs.OH_CryptoSymCipher
import cnames.structs.OH_CryptoSymKey
import cnames.structs.OH_CryptoSymKeyGenerator
import love.yinlin.exception.throwClean
import platform.harmony.symmetriccrypto.*
import platform.harmony.posix.memcpy

internal actual fun platformAes(key: ByteArray, padding: AES.Padding): AesBackend? {
    val material = key.copyOf()
    return PlatformAes(padding) { HarmonyAesBlocks(material, it) }
}

private class HarmonyAesBlocks(key: ByteArray, encrypt: Boolean) : AesBlocks {
    private var context: CPointer<OH_CryptoSymCipher>? = null
    private var symmetricKey: CPointer<OH_CryptoSymKey>? = null

    init {
        throwClean({
            memScoped {
                val algorithm = "AES${key.size * 8}"
                val generator = alloc<CPointerVar<OH_CryptoSymKeyGenerator>>()
                checkStatus(OH_CryptoSymKeyGenerator_Create(algorithm, generator.ptr))
                try {
                    val result = alloc<CPointerVar<OH_CryptoSymKey>>()
                    val blob = alloc<Crypto_DataBlob>()
                    key.usePinned {
                        blob.data = it.addressOf(0).reinterpret()
                        blob.len = key.size.toULong()
                        checkStatus(OH_CryptoSymKeyGenerator_Convert(generator.value, blob.ptr, result.ptr))
                    }
                    symmetricKey = checkNotNull(result.value)
                }
                finally {
                    OH_CryptoSymKeyGenerator_Destroy(generator.value)
                }
                val cipher = alloc<CPointerVar<OH_CryptoSymCipher>>()
                checkStatus(OH_CryptoSymCipher_Create("$algorithm|ECB|NoPadding", cipher.ptr))
                context = checkNotNull(cipher.value)
                val mode = if (encrypt) CRYPTO_ENCRYPT_MODE else CRYPTO_DECRYPT_MODE
                checkStatus(OH_CryptoSymCipher_Init(context, mode, symmetricKey, null))
            }
        }, ::close)
    }

    override fun transform(input: ByteArray, start: Int, count: Int, output: ByteArray, offset: Int) = memScoped {
        val source = alloc<Crypto_DataBlob>()
        val target = alloc<Crypto_DataBlob>()
        target.data = null
        target.len = 0u
        try {
            input.usePinned {
                source.data = it.addressOf(start).reinterpret()
                source.len = count.toULong()
                checkStatus(OH_CryptoSymCipher_Update(context, source.ptr, target.ptr))
            }
            check(target.len == count.toULong())
            output.usePinned { memcpy(it.addressOf(offset), checkNotNull(target.data), target.len) }
            Unit
        }
        finally {
            OH_Crypto_FreeDataBlob(target.ptr)
        }
    }

    override fun close() {
        context?.let { OH_CryptoSymCipher_Destroy(it) }
        symmetricKey?.let { OH_CryptoSymKey_Destroy(it) }
        context = null
        symmetricKey = null
    }

    private fun checkStatus(status: OH_Crypto_ErrCode) {
        check(status == CRYPTO_SUCCESS) { "OpenHarmony AES operation failed: $status" }
    }
}
