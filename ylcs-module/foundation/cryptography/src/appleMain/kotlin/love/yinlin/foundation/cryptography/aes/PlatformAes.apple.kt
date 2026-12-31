@file:OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)

package love.yinlin.foundation.cryptography.aes

import kotlinx.cinterop.*
import platform.CoreCrypto.*
import platform.posix.size_tVar

internal actual fun platformAes(key: ByteArray, padding: AES.Padding): AesBackend? {
    val material = key.copyOf()
    return PlatformAes(padding) { AppleAesBlocks(material, it) }
}

private class AppleAesBlocks(key: ByteArray, encrypt: Boolean) : AesBlocks {
    private val handle = memScoped {
        val result = alloc<CCCryptorRefVar>()
        val operation = if (encrypt) kCCEncrypt else kCCDecrypt
        val status = key.usePinned {
            CCCryptorCreate(operation.convert(), kCCAlgorithmAES.convert(), kCCOptionECBMode.convert(),
                it.addressOf(0), key.size.convert(), null, result.ptr)
        }
        check(status == kCCSuccess) { "Could not initialize CommonCrypto AES: $status" }
        checkNotNull(result.value)
    }

    override fun transform(input: ByteArray, start: Int, count: Int, output: ByteArray, offset: Int) = memScoped {
        val written = alloc<size_tVar>()
        input.usePinned { source ->
            output.usePinned { target ->
                val status = CCCryptorUpdate(handle, source.addressOf(start), count.convert(), target.addressOf(offset), count.convert(), written.ptr)
                check(status == kCCSuccess && written.value.toInt() == count) { "CommonCrypto AES update failed: $status" }
            }
        }
    }

    override fun close() {
        CCCryptorRelease(handle)
    }
}
