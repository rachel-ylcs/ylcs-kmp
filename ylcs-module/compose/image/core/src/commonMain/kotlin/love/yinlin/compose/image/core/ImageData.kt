package love.yinlin.compose.image.core

interface ImageData {
    val size: ImageSize
    val originalSize: ImageSize
    val byteCount: Long
    val isAnimated: Boolean get() = false
    fun forCache(): ImageData = this
}
