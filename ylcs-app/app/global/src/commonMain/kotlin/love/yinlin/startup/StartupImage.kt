package love.yinlin.startup

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.ImageManager
import love.yinlin.compose.image.core.ImageFormat
import love.yinlin.compose.image.loader.ImageConfiguration
import love.yinlin.foundation.StartupID
import love.yinlin.foundation.StartupPool
import love.yinlin.foundation.SyncStartup
import love.yinlin.foundation.SyncStartupFactory
import love.yinlin.compose.image.livephoto.LivePhoto
import love.yinlin.compose.image.animated.AnimatedWebp
import love.yinlin.compose.image.animated.Gif
import love.yinlin.compose.image.ico.Ico
import love.yinlin.compose.image.svg.Svg

@Stable
class StartupImage(pool: StartupPool, appName: String, configuration: ImageConfiguration) : SyncStartup(pool) {
    class Factory(
        private val appName: String = "Rachel",
        private val configuration: ImageConfiguration = ImageConfiguration(),
    ) : SyncStartupFactory<StartupImage>() {
        override val id: String = StartupID<StartupImage>()
        override fun build(pool: StartupPool): StartupImage = StartupImage(pool, appName, configuration)
    }

    init {
        val formats: List<ImageFormat> = [Svg, LivePhoto, Ico, Gif, AnimatedWebp]
        ImageManager.initialize(pool.rawContext, appName, configuration.copy(formats = formats + configuration.formats))
    }

    suspend fun clearCache() = ImageManager.clearCache()

    override fun destroy() = ImageManager.shutdown()
}
