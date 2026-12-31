@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.foundation.cryptography.xchacha20

import love.yinlin.foundation.cryptography.LinuxEvp

internal actual fun platformChaCha20(key: ByteArray, nonce: ByteArray): ChaCha20Transform? {
    val evp = LinuxEvp.system ?: return null
    val cipher = evp.chaCha20 ?: return null
    // XChaCha20 has a zero high counter word followed by the last eight bytes of its nonce.
    val iv = ByteArray(16)
    nonce.copyInto(iv, 4)
    return evp.open(cipher, key, encrypt = true, iv = iv)
}
