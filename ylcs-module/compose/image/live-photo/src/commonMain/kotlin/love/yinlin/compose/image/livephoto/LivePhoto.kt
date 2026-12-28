package love.yinlin.compose.image.livephoto

import androidx.compose.ui.unit.IntSize
import love.yinlin.exception.catchingError
import love.yinlin.compose.image.core.ImageData
import love.yinlin.compose.image.core.ImageDecodeContext
import love.yinlin.compose.image.core.ImageDecoder
import love.yinlin.compose.image.core.ImageSize
import love.yinlin.compose.image.core.RasterFrames
import love.yinlin.compose.image.core.ImageFormat
import love.yinlin.compose.image.core.ImageFormatGroup
import love.yinlin.compose.image.core.ImageProbe
import love.yinlin.compose.image.core.matchesImageSignature
import love.yinlin.compose.image.standard.Jpeg

object LivePhoto : ImageFormat {
    override val detectionGroups: List<ImageFormatGroup> = [Jpeg]
    override val detectOutsideGroups = true
    override val detectBefore: List<ImageFormat> = [Jpeg]

    override suspend fun detect(probe: ImageProbe): Boolean {
        if (probe.source.inputs.size == 2) return true
        if (probe.source.inputs.size != 1) return false
        val header = probe.readPrefix(0, 128) ?: return false
        if (header.matchesImageSignature(0, "PK\u0003\u0004") || isHeifCover(header)) return true
        if (!Jpeg.matches(header) && !header.matchesImageSignature(4, "ftyp")) return false
        val bytes = probe.input(0).readByteArray() ?: return false
        return isHeifCover(bytes) || findEmbeddedMotionPhoto(bytes) != null
    }

    override fun create(): ImageDecoder = ImageDecoder { context ->
        val cover = requireNotNull(context.input(0).readByteArray()) { "Live Photo cover requires encoded bytes" }
        if (context.source.inputs.size == 2) {
            val motion = if (context.source.options.animated || isHeifCover(cover)) {
                requireNotNull(context.input(1).readByteArray()) { "Live Photo motion requires encoded bytes" }
            } else null
            decode(context, cover, motion)
        }
        else if (cover.matchesImageSignature(0, "PK\u0003\u0004")) {
            val [photo, video] = readLivePhotoArchive(cover, context.maxSourceBytes, context.source.options.animated)
            decode(context, photo, video)
        }
        else {
            val motion = findEmbeddedMotionPhoto(cover)
            if (motion == null) decode(context, cover, null)
            else {
                val photo = cover.copyOf(motion.photoEnd)
                val video = if (context.source.options.animated || isHeifCover(photo)) cover.copyOfRange(motion.videoStart, motion.videoEnd) else null
                decode(context, photo, video)
            }
        }
    }

    private suspend fun decode(
        context: ImageDecodeContext,
        cover: ByteArray,
        motion: ByteArray?,
    ): ImageData {
        val retained = cover.size.toLong() + (motion?.size ?: 0)
        require(cover.isNotEmpty() && retained <= context.maxSourceBytes) { "Live Photo input exceeds the byte budget" }
        val raster = context.raster
        val animated = context.source.options.animated
        return raster.decodeSequence(retained) {
            if (motion == null) livePhotoPlatform.openCover(cover, raster)
            else {
                var frames: RasterFrames? = null
                val error = catchingError { frames = livePhotoPlatform.openCover(cover, raster) }
                if (error != null && (error is Error || !isHeifCover(cover))) throw error
                LivePhotoDecoder.open(frames, motion, animated) { bytes, size ->
                    livePhotoPlatform.openVideo(bytes, context.temporaryDirectory, size) { original ->
                        val sampled = ImageSize(original.width, original.height).sampled(raster.targetSize, raster.scaleToFill, raster.maxDecodePixels)
                        IntSize(sampled.width, sampled.height)
                    }
                } ?: throw checkNotNull(error)
            }
        }
    }
}
