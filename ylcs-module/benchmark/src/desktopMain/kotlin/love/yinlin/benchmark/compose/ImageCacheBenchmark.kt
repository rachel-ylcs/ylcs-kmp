package love.yinlin.benchmark.compose

import androidx.compose.ui.unit.IntSize
import kotlinx.benchmark.*
import kotlinx.coroutines.runBlocking
import love.yinlin.compose.image.ImageManager
import love.yinlin.compose.image.core.ImageOptions
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.image.data.ImageConfiguration
import love.yinlin.compose.image.standard.BytesImageInput
import love.yinlin.foundation.PlatformContext
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class ImageCacheBenchmark {
    private lateinit var source: ImageSource
    private val exact = IntSize(64, 64)
    private val smaller = IntSize(32, 32)

    @Setup
    open fun prepare() {
        synchronized(ImageManager) {
            if (!ImageManager.isReady) ImageManager.initialize(
                PlatformContext.Instance,
                appName = "RachelImageCacheBenchmark",
                configuration = ImageConfiguration(maxDiskCacheBytes = 0),
            )
        }
        val image = BufferedImage(128, 128, BufferedImage.TYPE_INT_RGB)
        val bytes = ByteArrayOutputStream().apply { check(ImageIO.write(image, "png", this)) }.toByteArray()
        source = ImageSource(BytesImageInput(bytes), ImageOptions.DisableAnimate)
        runBlocking { ImageManager.load(source, exact) }
    }

    @Benchmark
    open fun exactMemoryHit(): Int = runBlocking { ImageManager.load(source, exact).size.width }

    @Benchmark
    open fun reuseLargerCachedImage(): Int = runBlocking { ImageManager.load(source, smaller).size.width }
}
