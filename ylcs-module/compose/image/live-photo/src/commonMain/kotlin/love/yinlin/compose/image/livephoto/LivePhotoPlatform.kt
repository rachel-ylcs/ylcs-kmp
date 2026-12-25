package love.yinlin.compose.image.livephoto

import love.yinlin.foundation.fs.File
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.core.RasterDecodeContext
import love.yinlin.compose.image.core.RasterFrames

internal interface LivePhotoPlatform {
    fun openCover(bytes: ByteArray, raster: RasterDecodeContext): RasterFrames = raster.openFrames(bytes)
    suspend fun openVideo(bytes: ByteArray, directory: File?, coverSize: IntSize?, sampleSize: (IntSize) -> IntSize): LivePhotoVideo? = null
}

internal expect val livePhotoPlatform: LivePhotoPlatform
