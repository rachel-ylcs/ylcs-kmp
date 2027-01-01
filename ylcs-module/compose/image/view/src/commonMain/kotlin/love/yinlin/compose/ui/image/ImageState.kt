package love.yinlin.compose.ui.image

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.data.ImageLoadStatus
import love.yinlin.compose.image.loader.ImageProgress
import love.yinlin.compose.image.loader.ImageRequest
import love.yinlin.compose.image.loader.ImageResult
import love.yinlin.compose.image.loader.ImageDecodeException
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.state.mutableEnumStateOf
import love.yinlin.compose.state.mutableRefStateOf
import kotlin.time.TimeSource

@Stable
class ImageState {
    var status by mutableEnumStateOf(ImageLoadStatus.Empty)
        internal set

    internal var feedbackStatus: ImageLoadStatus? by mutableStateOf(null)
    internal var result: ImageResult? by mutableRefStateOf(null)

    var error: Throwable? by mutableStateOf(null)
        internal set

    val canRetry: Boolean get() = status == ImageLoadStatus.Error && error !is ImageDecodeException
    var progress by mutableStateOf(ImageProgress())
        internal set

    private var loadingStarted: TimeSource.Monotonic.ValueTimeMark? = null
    private var displayed = false
    private var fadeResult: ImageResult? = null

    fun loadingElapsedMillis(): Long = loadingStarted?.elapsedNow()?.inWholeMilliseconds ?: 0L

    var size: IntSize? by mutableStateOf(null)
        internal set

    var isPlaying by mutableStateOf(true)

    val imageSize: IntSize? get() = result?.size
    val originalSize: IntSize? get() = result?.originalSize

    private var animated by mutableStateOf(false)
    val isAnimated: Boolean get() = animated

    val isMemoryCacheHit: Boolean get() = result?.isMemoryCacheHit == true
    private var zoomState: ImageZoomState? = null

    val zoom: ImageZoomState get() = zoomState ?: ImageZoomState().also {
        it.updateBounds(contentViewport, contentBounds)
        zoomState = it
    }

    private var geometry: ImageGeometry? by mutableStateOf(null)
    private var cachedGeometry: ImageGeometry? = null
    private var cachedResult: ImageResult? = null
    private var cachedViewport = IntSize.Zero
    private var cachedBounds = Rect.Zero
    internal val contentViewport: IntSize get() = size ?: IntSize.Zero
    internal val zoomEnabled: Boolean get() = geometry?.zoom == true

    private val contentBounds: Rect get() {
        val geometry = geometry ?: return Rect.Zero
        val result = activeResult(geometry.source, geometry.version, geometry.ready) ?: return Rect.Zero
        val viewport = contentViewport
        if (cachedGeometry !== geometry || cachedResult !== result || cachedViewport != viewport) {
            cachedGeometry = geometry
            cachedResult = result
            cachedViewport = viewport
            cachedBounds = geometry.bounds(result.size, viewport)
        }
        return cachedBounds
    }

    val contentRect: Rect get() {
        val bounds = contentBounds
        if (bounds.isEmpty) return Rect.Zero
        if (geometry?.zoom != true) return bounds
        val viewport = contentViewport
        val center = Offset(viewport.width / 2f, viewport.height / 2f)
        return Rect(center + (bounds.topLeft - center) * zoom.scale + zoom.translation,
            bounds.size * zoom.scale)
    }

    internal fun activeResult(source: ImageSource?, version: String?, ready: Boolean): ImageResult? = result.takeIf { ready && this.source == source && this.version == version }

    internal fun updateGeometry(geometry: ImageGeometry) {
        if (this.geometry != geometry) {
            this.geometry = geometry
            updateZoomBounds()
        }
    }

    internal fun updateSize(size: IntSize) {
        if (this.size != size) {
            this.size = size
            updateZoomBounds()
        }
    }

    private fun updateZoomBounds() {
        zoomState?.updateBounds(contentViewport, contentBounds)
    }

    internal var reloadKey by mutableIntStateOf(0)
        private set
    internal var source: ImageSource? = null
    internal var version: String? = null
    internal var retainedRequest: ImageRequest? = null
    internal var retainedGeneration = -1L
    internal var visible by mutableStateOf(false)

    fun retry() {
        retainedRequest = null
        reloadKey++
    }

    internal fun begin(source: ImageSource?, version: String?) {
        val changed = this.source != source || this.version != version
        if (changed) {
            result = null
            animated = false
            cachedResult = null
            cachedGeometry = null
            cachedBounds = Rect.Zero
            retainedRequest = null
            displayed = false
            fadeResult = null
            zoomState?.reset()
        }
        this.source = source
        this.version = version
        if (changed) updateZoomBounds()
        error = null
        progress = ImageProgress()
        loadingStarted = if (source == null) null else TimeSource.Monotonic.markNow()
        status = if (source == null) ImageLoadStatus.Empty else ImageLoadStatus.Loading
        feedbackStatus = if (source == null) ImageLoadStatus.Empty else null
    }

    internal fun success(request: ImageRequest, generation: Long, result: ImageResult) {
        retainedRequest = request
        retainedGeneration = generation
        success(result)
    }

    internal fun success(result: ImageResult) {
        fadeResult = result.takeIf { !displayed && !it.isMemoryCacheHit }
        displayed = true
        this.result = result
        animated = result.isAnimated
        if (cachedResult !== result) cachedResult = null
        updateZoomBounds()
        error = null
        status = ImageLoadStatus.Success
        feedbackStatus = null
        loadingStarted = null
    }

    internal fun consumeFade(result: ImageResult): Boolean {
        val pending = fadeResult === result
        fadeResult = null
        return pending
    }

    internal fun failure(error: Throwable) {
        this.error = error
        status = ImageLoadStatus.Error
        feedbackStatus = ImageLoadStatus.Error
        loadingStarted = null
    }
}

@Composable
fun rememberImageState(): ImageState = remember { ImageState() }
