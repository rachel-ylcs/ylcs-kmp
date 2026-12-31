package love.yinlin.foundation.cryptography.aes

import love.yinlin.foundation.cryptography.Cipher
import love.yinlin.foundation.cryptography.IncrementalCipher

internal abstract class AesBackend : Cipher(), IncrementalCipher

internal expect fun platformAes(key: ByteArray, padding: AES.Padding): AesBackend?
