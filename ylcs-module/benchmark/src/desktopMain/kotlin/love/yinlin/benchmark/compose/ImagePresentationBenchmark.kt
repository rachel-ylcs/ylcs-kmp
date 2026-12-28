package love.yinlin.benchmark.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.benchmark.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import love.yinlin.compose.image.ImageManager
import love.yinlin.compose.image.core.ImageOptions
import love.yinlin.compose.image.core.ImageInput
import love.yinlin.compose.image.core.ImageFetchContext
import love.yinlin.compose.image.core.ImageInputResult
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.image.data.ImageConfiguration
import love.yinlin.compose.image.data.ImageLoadStatus
import love.yinlin.compose.image.standard.BytesImageInput
import love.yinlin.compose.ui.image.BasicImage
import love.yinlin.compose.ui.image.ImagePlaceholder
import love.yinlin.compose.ui.image.ImageState
import love.yinlin.foundation.PlatformContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.impl.use
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.concurrent.locks.LockSupport
import javax.imageio.ImageIO

@OptIn(ExperimentalComposeUiApi::class)
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class ImagePresentationBenchmark {
    private val columns = 4
    private val side = 24
    private val layoutSize = DpSize(side.dp, side.dp)
    private val placeholder = ImagePlaceholder(layoutSize, loading = {}, error = {}, empty = {})
    private val options = ImageOptions(animated = false, fadeIn = false)
    private lateinit var input: BytesImageInput
    private lateinit var cached: List<ImageSource>
    private lateinit var scene: ImageComposeScene
    private var iteration = 0L

    @Setup
    open fun prepare() {
        ImageManager.initialize(PlatformContext.Instance, "RachelImagePresentationBenchmark", ImageConfiguration(maxDiskCacheBytes = 0))
        val image = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB)
        for (y in 0 ..< image.height) {
            for (x in 0 ..< image.width) image.setRGB(x, y, 0xff500000.toInt() or (y shl 8) or x)
        }
        val png = ByteArrayOutputStream().apply { check(ImageIO.write(image, "png", this)) }.toByteArray()
        input = BytesImageInput(png)
        cached = List(columns * columns) { ImageSource(input, options.copy(key = "cached-$it")) }
        runBlocking {
            for (source in cached) ImageManager.load(source, IntSize(side, side))
        }
        scene = ImageComposeScene(columns * side, columns * side)
        check(mount(cached, expectedMemoryHits = cached.size) == columns * side)
        scene.render().use { frame ->
            Bitmap.makeFromImage(frame).use { check(it.getColor(side / 2, side / 2) ushr 24 == 255) }
        }
    }

    @TearDown
    open fun cleanup() {
        scene.close()
        ImageManager.shutdown()
    }

    @Benchmark
    open fun drawLoadedGrid(): Int = scene.render().use { it.width }

    @Benchmark
    open fun mountCachedGrid(): Int = mount(cached)

    @Benchmark
    open fun mountMixedGrid(): Int {
        val version = iteration++
        return mount(List(cached.size) { index ->
            if (index < cached.size - columns) cached[index]
            else ImageSource(input, options.copy(key = "cold-$version-$index"))
        })
    }

    @Benchmark
    @BenchmarkMode(Mode.SampleTime)
    open fun mountMixedGridLatency(): Int = mountMixedGrid()

    @Benchmark
    @BenchmarkMode(Mode.SampleTime)
    open fun mountGridWaitingForInputSlots(): Int = mountGridWithOccupiedSlots(useMemorySlots = false)

    @Benchmark
    @BenchmarkMode(Mode.SampleTime)
    open fun mountGridUsingMemorySlots(): Int = mountGridWithOccupiedSlots(useMemorySlots = true)

    private fun mountGridWithOccupiedSlots(useMemorySlots: Boolean): Int = runBlocking {
        val version = iteration++
        val release = CompletableDeferred<Unit>()
        val started = List(6) { CompletableDeferred<Unit>() }
        val slowLoads = started.mapIndexed { index, signal ->
            async {
                val slow = object : ImageInput {
                    override val cacheKey = "slow-$index"
                    override suspend fun fetch(context: ImageFetchContext): ImageInputResult {
                        signal.complete(Unit)
                        release.await()
                        return input.fetch(context)
                    }
                }
                ImageManager.load(ImageSource(slow, options.copy(key = "blocked-$version")), IntSize(side, side))
            }
        }
        started.awaitAll()
        val timer = launch(Dispatchers.Default) {
            delay(30)
            release.complete(Unit)
        }
        val residentInput = if (useMemorySlots) input else object : ImageInput by input {
            override val isInMemory = false
        }
        val sources = List(cached.size) { index ->
            if (index < cached.size - 2) cached[index]
            else ImageSource(residentInput, options.copy(key = "ready-$version-$index"))
        }
        try {
            mount(sources)
        }
        finally {
            for (load in slowLoads) load.cancel()
            for (load in slowLoads) load.join()
            timer.cancelAndJoin()
        }
    }

    private fun mount(sources: List<ImageSource>, expectedMemoryHits: Int? = null): Int {
        val states = List(sources.size) { ImageState() }
        scene.setContent {
            Column {
                for (start in sources.indices step columns) {
                    Row {
                        for (index in start ..< start + columns) {
                            BasicImage(sources[index], Modifier.size(side.dp), state = states[index], placeholder = placeholder)
                        }
                    }
                }
            }
        }
        val deadline = System.nanoTime() + 5_000_000_000L
        while (true) {
            val ready = states.all { it.status == ImageLoadStatus.Success }
            val width = scene.render(System.nanoTime()).use { it.width }
            if (ready) {
                if (expectedMemoryHits != null) check(states.count { it.isMemoryCacheHit } == expectedMemoryHits)
                return width
            }
            check(states.none { it.status == ImageLoadStatus.Error }) { "Image grid failed to load" }
            check(System.nanoTime() < deadline) { "Image grid did not load" }
            if (states.any { it.status != ImageLoadStatus.Success }) LockSupport.parkNanos(40_000L)
        }
    }
}
