package love.yinlin.compose.image.core

fun interface ImageDecoder {
    suspend fun decode(context: ImageDecodeContext): ImageData
}
