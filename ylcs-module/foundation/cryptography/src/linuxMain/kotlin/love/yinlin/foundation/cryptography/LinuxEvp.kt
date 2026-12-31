@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.foundation.cryptography

import kotlinx.cinterop.*
import love.yinlin.exception.throwClean
import love.yinlin.foundation.cryptography.aes.AesBlocks
import love.yinlin.foundation.cryptography.xchacha20.ChaCha20Transform
import platform.posix.RTLD_LOCAL
import platform.posix.RTLD_NOW
import platform.posix.dlclose
import platform.posix.dlopen
import platform.posix.dlsym

/** Binds to the distribution's OpenSSL 3 at runtime. */
internal class LinuxEvp private constructor(
    private val fetch: CPointer<CFunction<(COpaquePointer?, CPointer<ByteVar>, COpaquePointer?) -> COpaquePointer?>>,
    private val create: CPointer<CFunction<() -> COpaquePointer?>>,
    private val destroy: CPointer<CFunction<(COpaquePointer) -> Unit>>,
    private val init: CPointer<CFunction<(COpaquePointer, COpaquePointer, CPointer<ByteVar>, CPointer<ByteVar>?, Int, COpaquePointer?) -> Int>>,
    private val noPadding: CPointer<CFunction<(COpaquePointer, Int) -> Int>>,
    private val update: CPointer<CFunction<(COpaquePointer, CPointer<ByteVar>, CPointer<IntVar>, CPointer<ByteVar>, Int) -> Int>>,
) {
    companion {
        val system: LinuxEvp? by lazy { load() }

        private fun load(): LinuxEvp? {
            val library = dlopen("libcrypto.so.3", RTLD_NOW or RTLD_LOCAL) ?: return null
            val fetch = dlsym(library, "EVP_CIPHER_fetch")
            val create = dlsym(library, "EVP_CIPHER_CTX_new")
            val destroy = dlsym(library, "EVP_CIPHER_CTX_free")
            val init = dlsym(library, "EVP_CipherInit_ex2")
            val noPadding = dlsym(library, "EVP_CIPHER_CTX_set_padding")
            val update = dlsym(library, "EVP_CipherUpdate")
            if (fetch == null || create == null || destroy == null || init == null || noPadding == null || update == null) {
                dlclose(library)
                return null
            }
            // The loaded library backs the cached algorithms for the lifetime of the process.
            return LinuxEvp(fetch.reinterpret(), create.reinterpret(), destroy.reinterpret(),
                init.reinterpret(), noPadding.reinterpret(), update.reinterpret())
        }
    }

    private fun cipher(name: String): COpaquePointer? = memScoped {
        fetch(null, name.cstr.getPointer(this), null)
    }

    private val aes128 by lazy { cipher("AES-128-ECB") }
    private val aes192 by lazy { cipher("AES-192-ECB") }
    private val aes256 by lazy { cipher("AES-256-ECB") }
    val chaCha20 by lazy { cipher("ChaCha20") }

    fun aes(keySize: Int): COpaquePointer? = when (keySize) {
        16 -> aes128
        24 -> aes192
        32 -> aes256
        else -> error("Invalid AES key size")
    }

    fun open(cipher: COpaquePointer, key: ByteArray, encrypt: Boolean, iv: ByteArray? = null): Session {
        val ctx = checkNotNull(create()) { "OpenSSL could not allocate a cipher context" }
        return throwClean({
            val mode = if (encrypt) 1 else 0
            val status = key.usePinned { pinned ->
                if (iv == null) init(ctx, cipher, pinned.addressOf(0), null, mode, null)
                else iv.usePinned { init(ctx, cipher, pinned.addressOf(0), it.addressOf(0), mode, null) }
            }
            check(status == 1 && noPadding(ctx, 0) == 1) { "OpenSSL could not initialize the cipher" }
            Session(ctx)
        }) { destroy(ctx) }
    }

    inner class Session(private val ctx: COpaquePointer) : AesBlocks, ChaCha20Transform {
        override fun transform(input: ByteArray, start: Int, count: Int, output: ByteArray, offset: Int) {
            memScoped {
                val length = alloc<IntVar>()
                input.usePinned { source ->
                    output.usePinned { destination ->
                        val status = update(ctx, destination.addressOf(offset), length.ptr, source.addressOf(start), count)
                        check(status == 1 && length.value == count) { "OpenSSL cipher update failed" }
                    }
                }
            }
        }

        override fun apply(input: ByteArray, start: Int, count: Int, output: ByteArray, offset: Int) =
            transform(input, start, count, output, offset)

        override fun close() {
            destroy(ctx)
        }
    }
}
