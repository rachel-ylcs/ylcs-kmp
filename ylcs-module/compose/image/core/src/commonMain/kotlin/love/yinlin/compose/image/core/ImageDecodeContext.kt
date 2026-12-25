package love.yinlin.compose.image.core

import love.yinlin.foundation.fs.File

interface ImageDecodeContext : ImageProbe {
    val maxSourceBytes: Int
    val temporaryDirectory: File?
    val raster: RasterDecodeContext
}
