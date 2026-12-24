package love.yinlin.compose.image.input

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.data.ImageInputData

@Stable
internal object LivePhotoImageInput : ImageInput<ImageSource.LivePhoto> {
    override val sourceClass = ImageSource.LivePhoto::class

    override fun cacheKey(source: ImageSource.LivePhoto): String = "live:${source.contentKey}"

    fun checkBudget(source: ImageSource.LivePhoto, maxBytes: Int) {
        require(source.photo.isNotEmpty() && source.video.isNotEmpty() && source.photo.size.toLong() + source.video.size <= maxBytes) {
            "Live Photo exceeds the image input byte budget or is missing a resource"
        }
    }

    override suspend fun read(source: ImageSource.LivePhoto, context: ImageInputContext): ImageInputData {
        checkBudget(source, context.maxBytes)
        return ImageInputData(source.photo, source.video)
    }
}
