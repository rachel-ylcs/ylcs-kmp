package love.yinlin.compose.image.core

import androidx.compose.runtime.Stable
import androidx.compose.ui.unit.IntSize
import love.yinlin.bit.highInt
import love.yinlin.bit.lowInt
import love.yinlin.bit.pack
import kotlin.math.sqrt

@Stable
inline value class ImageSize private constructor(private val packedValue: Long) {
    val width: Int get() = packedValue.highInt
    val height: Int get() = packedValue.lowInt

    init {
        require(width > 0 && height > 0) { "Invalid image dimensions" }
    }

    constructor(width: Int, height: Int) : this(width pack height)
    constructor(size: IntSize) : this(size.width, size.height)

    val pixels: Long get() = width.toLong() * height

    val asIntSize: IntSize get() = IntSize(width, height)

    fun copy(width: Int = this.width, height: Int = this.height): ImageSize = ImageSize(width, height)

    operator fun component1(): Int = width

    operator fun component2(): Int = height

    override fun toString(): String = "ImageSize(width=$width, height=$height)"

    fun sampled(target: ImageSize?, scaleToFill: Boolean, maxDecodePixels: Long): ImageSize {
        require(pixels <= 64L * 1024 * 1024) { "Image exceeds the source pixel budget" }
        require(maxDecodePixels > 0)

        val scale = if (target == null) 1.0 else {
            val sx = target.width.toDouble() / width
            val sy = target.height.toDouble() / height
            minOf(1.0, if (scaleToFill) maxOf(sx, sy) else minOf(sx, sy))
        }

        val multiplier = minOf(scale, sqrt(maxDecodePixels.toDouble() / pixels), 16384.0 / width, 16384.0 / height)
        val sampledHeight = minOf(maxOf(1, (height * multiplier).toInt()).toLong(), maxDecodePixels).toInt()
        val sampledWidth = minOf(maxOf(1, (width * multiplier).toInt()).toLong(), maxDecodePixels / sampledHeight).toInt()

        return ImageSize(sampledWidth, sampledHeight)
    }
}
