package love.yinlin.foundation.cryptography

internal abstract class AesBackend : Cipher(), IncrementalCipher

internal expect fun platformAes(key: ByteArray, padding: AES.Padding): AesBackend?
