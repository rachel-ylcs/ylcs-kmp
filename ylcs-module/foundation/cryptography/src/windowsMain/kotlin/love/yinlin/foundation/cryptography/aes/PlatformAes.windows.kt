@file:OptIn(ExperimentalForeignApi::class)

package love.yinlin.foundation.cryptography.aes

import kotlinx.cinterop.*
import love.yinlin.exception.throwClean
import platform.windows.*

internal actual fun platformAes(key: ByteArray, padding: AES.Padding): AesBackend? {
    val material = key.copyOf()
    return PlatformAes(padding) { WindowsAesBlocks(material, it) }
}

private class WindowsAesBlocks(key: ByteArray, private val encrypt: Boolean) : AesBlocks {
    private val handle = memScoped {
        val result = alloc<BCRYPT_KEY_HANDLEVar>()
        key.usePinned {
            checkStatus(BCryptGenerateSymmetricKey(aesProvider, result.ptr, null, 0u, it.addressOf(0).reinterpret(), key.size.toUInt(), 0u))
        }
        checkNotNull(result.value)
    }

    override fun transform(input: ByteArray, start: Int, count: Int, output: ByteArray, offset: Int) = memScoped {
        val written = alloc<ULONGVar>()
        input.usePinned { source ->
            output.usePinned { target ->
                val from = source.addressOf(start).reinterpret<UByteVar>()
                val into = target.addressOf(offset).reinterpret<UByteVar>()
                val length = count.toUInt()
                val status = if (encrypt) BCryptEncrypt(handle, from, length, null, null, 0u, into, length, written.ptr, 0u)
                else BCryptDecrypt(handle, from, length, null, null, 0u, into, length, written.ptr, 0u)
                checkStatus(status)
                check(written.value == length)
            }
        }
    }

    override fun close() {
        BCryptDestroyKey(handle)
    }
}

// The process keeps one immutable provider. Each session owns and destroys a separate key.
private val aesProvider by lazy {
    memScoped {
        val provider = alloc<BCRYPT_ALG_HANDLEVar>()
        checkStatus(BCryptOpenAlgorithmProvider(provider.ptr, "AES", null, 0u))
        val handle = checkNotNull(provider.value)
        throwClean({
            val mode = "ChainingModeECB"
            checkStatus(BCryptSetProperty(handle, "ChainingMode", mode.wcstr.getPointer(this).reinterpret(), ((mode.length + 1) * 2).toUInt(), 0u))
            handle
        }, { BCryptCloseAlgorithmProvider(handle, 0u) })
    }
}

private fun checkStatus(status: Int) {
    check(status >= 0) { "Windows AES operation failed: 0x${status.toUInt().toString(16)}" }
}
