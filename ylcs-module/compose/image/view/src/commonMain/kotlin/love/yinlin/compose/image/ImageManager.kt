package love.yinlin.compose.image

import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.loader.ImageLoader
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import love.yinlin.compose.state.mutableRefStateOf
import love.yinlin.compose.image.data.ImageConfiguration
import love.yinlin.compose.image.loader.ImageRequest
import love.yinlin.concurrent.Lock
import love.yinlin.exception.catchingError
import love.yinlin.foundation.NetClient
import love.yinlin.foundation.PlatformContext
import love.yinlin.foundation.buildFileClient
import love.yinlin.foundation.fs.PlatformFileSystem
import love.yinlin.compose.image.network.HttpImageReader
import love.yinlin.compose.image.core.ImageData
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.platform.Platform
import love.yinlin.platform.platform

/**
 * 应用唯一的图片管理器，只能成功 initialize 一次。
 * 未就绪时图片组件显示空占位；初始化完成后自动开始加载。
 */
object ImageManager {
    private val lock = Lock()
    private var initialized = false
    private var active: ImageLoader? by mutableRefStateOf(null)
    private var client: NetClient? = null
    private var platformContext: PlatformContext? = null

    internal val loaderOrNull: ImageLoader? get() = active
    internal val loader: ImageLoader get() = lock.synchronized {
        checkNotNull(active) { "Initialize ImageManager before displaying images" }
    }

    val isReady: Boolean get() = active != null
    val configuration: ImageConfiguration get() = loader.configuration
    val context: PlatformContext get() = lock.synchronized { checkNotNull(platformContext) { "ImageManager is not initialized" } }
    val memoryCacheSize: Long get() = active?.memoryCacheSize ?: 0L

    fun initialize(
        context: PlatformContext,
        appName: String = "Rachel",
        configuration: ImageConfiguration = ImageConfiguration(),
    ) {
        lock.synchronized {
            check(!initialized) { "ImageManager can only be initialized once" }

            val boundConfiguration = configuration.copy(formats = configuration.formats.toList())
            val network = buildFileClient()

            catchingError {
                val directory = if (platform in Platform.Web) null else boundConfiguration.cacheDirectory ?: PlatformFileSystem.cachePath(context, appName)
                val service = ImageLoader(HttpImageReader(network.delegate)::read, boundConfiguration.formats.asReversed(), boundConfiguration, directory) { request, fetch, progress ->
                    ImageLoadSession(request, boundConfiguration.maxSourceBytes, boundConfiguration.maxDecodePixels, directory, fetch, progress)
                }
                platformContext = context
                client = network
                initialized = true
                active = service
            }?.let { error ->
                network.close()
                throw error
            }
        }
    }

    suspend fun clearCache() = loader.clearCache()

    suspend fun load(source: ImageSource, targetSize: IntSize? = null): ImageData =
        loader.load(ImageRequest(source, targetSize = targetSize)).data

    fun shutdown() {
        lock.synchronized {
            val service = active
            active = null
            service?.close()
            client?.close()
            client = null
            platformContext = null
        }
    }
}
