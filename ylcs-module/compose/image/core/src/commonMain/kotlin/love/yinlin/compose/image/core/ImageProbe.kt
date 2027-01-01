package love.yinlin.compose.image.core

import androidx.compose.runtime.Stable

@Stable
interface ImageProbe {
    val source: ImageSource
    suspend fun input(index: Int, cacheEncoded: Boolean = true): ImageInputResult
    suspend fun readPrefix(index: Int, maxBytes: Int): ByteArray? = input(index).readPrefix(maxBytes)

    companion {
        fun matchSignature(bytes: ByteArray, offset: Int, signature: String): Boolean {
            if (offset < 0 || offset > bytes.size - signature.length) return false
            for (index in signature.indices) {
                if (bytes[offset + index] != signature[index].code.toByte()) return false
            }
            return true
        }
    }
}
