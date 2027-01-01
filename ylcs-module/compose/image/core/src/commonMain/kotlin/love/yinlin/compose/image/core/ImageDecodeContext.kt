package love.yinlin.compose.image.core

import androidx.compose.runtime.Stable
import love.yinlin.foundation.fs.File

@Stable
interface ImageDecodeContext : ImageProbe {
    val maxSourceBytes: Int
    val temporaryDirectory: File?
    val raster: RasterDecodeContext
}
