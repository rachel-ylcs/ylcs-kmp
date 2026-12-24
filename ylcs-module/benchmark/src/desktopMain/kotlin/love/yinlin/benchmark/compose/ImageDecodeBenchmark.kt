package love.yinlin.benchmark.compose

import androidx.compose.ui.unit.IntSize
import kotlinx.benchmark.*
import kotlinx.coroutines.runBlocking
import love.yinlin.compose.image.ImageManager
import love.yinlin.compose.image.data.ImageConfiguration
import love.yinlin.compose.image.data.ImageDecodeOptions
import love.yinlin.compose.image.decoder.IcoImageFormat
import love.yinlin.compose.image.decoder.PngImageFormat
import love.yinlin.foundation.PlatformContext
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian
import love.yinlin.media.DesktopVideoFrameReader
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class ImageDecodeBenchmark {
    private lateinit var png: ByteArray
    private lateinit var ico: ByteArray
    private lateinit var video: Path
    private val options = ImageDecodeOptions(targetSize = IntSize(64, 64), animated = false)

    @Setup
    open fun prepare() {
        synchronized(ImageManager) {
            if (!ImageManager.isReady) ImageManager.initialize(PlatformContext.Instance, appName = "RachelImageBenchmark", configuration = ImageConfiguration(maxDiskCacheBytes = 0))
        }
        val image = BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 ..< image.height) {
            for (x in 0 ..< image.width) image.setRGB(x, y, ((x + 128) shl 24) or (y shl 16) or (x shl 8) or (x xor y))
        }
        png = ByteArrayOutputStream().apply { check(ImageIO.write(image, "png", this)) }.toByteArray()
        ico = ByteArrayIO(22 + png.size).write {
            writeShort(2, 1, Endian.LITTLE)
            writeShort(4, 1, Endian.LITTLE)
            writeByte(6, 128.toByte())
            writeByte(7, 128.toByte())
            writeInt(14, png.size, Endian.LITTLE)
            writeInt(18, 22, Endian.LITTLE)
            writeByteArray(22, png)
        }
        video = Files.createTempFile("rachel-live-photo-benchmark", ".mov")
        checkNotNull(javaClass.getResourceAsStream("/live-photo-color-bars.mov")).use {
            Files.write(video, it.readBytes())
        }
    }

    @TearDown
    open fun cleanup() {
        Files.deleteIfExists(video)
    }

    @Benchmark
    open fun decodePngThumbnail(): Int = runBlocking {
        PngImageFormat.open(png, options).use { it.frame(0).width }
    }

    @Benchmark
    open fun decodeIcoThumbnail(): Int = runBlocking {
        IcoImageFormat.open(ico, options).use { it.frame(0).width }
    }

    @Benchmark
    open fun openAndReadFirstVideoFrame(): Int = runBlocking {
        DesktopVideoFrameReader.open(video.toString()).use { reader ->
            reader.frame(0).use { it.width }
        }
    }
}
