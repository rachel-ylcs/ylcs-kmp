@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.foundation.cryptography.aes

import love.yinlin.foundation.cryptography.LinuxEvp

internal actual fun platformAes(key: ByteArray, padding: AES.Padding): AesBackend? {
    val evp = LinuxEvp.system ?: return null
    val cipher = evp.aes(key.size) ?: return null
    val material = key.copyOf()
    return PlatformAes(padding) { encrypt -> evp.open(cipher, material, encrypt) }
}
