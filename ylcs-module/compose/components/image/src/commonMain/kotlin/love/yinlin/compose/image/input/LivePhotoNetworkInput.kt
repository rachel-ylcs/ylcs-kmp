package love.yinlin.compose.image.input

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.data.ImageInputData

@Stable
internal object LivePhotoNetworkInput : ImageInput<ImageSource.LivePhoto.Network> {
    override val sourceClass = ImageSource.LivePhoto.Network::class

    override fun cacheKey(source: ImageSource.LivePhoto.Network): String {
        val photo = WebImageInput.cacheKey(source.photo)
        return "live-web:${photo.length}:$photo${WebImageInput.cacheKey(source.video)}"
    }

    override suspend fun read(source: ImageSource.LivePhoto.Network, context: ImageInputContext): ImageInputData {
        require(isHttp(source.photo.url) && isHttp(source.video.url)) { "Expected HTTP Live Photo resources" }
        return context.livePhotoNetwork(source)
    }

    private fun isHttp(url: String): Boolean = url.startsWith("https://", true) || url.startsWith("http://", true)
}
