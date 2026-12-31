package love.yinlin.foundation.cryptography.aes

import love.yinlin.foundation.cryptography.Cipher
import love.yinlin.foundation.cryptography.IncrementalCipher

internal abstract class AESBackend : Cipher(), IncrementalCipher
