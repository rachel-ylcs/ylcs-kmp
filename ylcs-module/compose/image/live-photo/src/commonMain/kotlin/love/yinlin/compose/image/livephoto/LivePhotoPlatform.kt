package love.yinlin.compose.image.livephoto

import love.yinlin.foundation.fs.File
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.core.RasterDecodeContext
import love.yinlin.compose.image.core.RasterFrames

internal expect object LivePhotoPlatform {
    fun openCover(bytes: ByteArray, raster: RasterDecodeContext): RasterFrames

    suspend fun openVideo(bytes: ByteArray, directory: File?, coverSize: IntSize?, sampleSize: (IntSize) -> IntSize): LivePhotoVideo?
}
