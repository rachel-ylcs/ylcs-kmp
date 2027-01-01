package love.yinlin.compose.image.core

import androidx.compose.runtime.Stable

@Stable
fun interface ImageDecoder {
    suspend fun decode(context: ImageDecodeContext): ImageData
}
