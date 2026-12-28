package love.yinlin.benchmark.compose

import androidx.compose.ui.unit.IntSize
import com.sun.net.httpserver.HttpServer
import kotlinx.benchmark.*
import kotlinx.coroutines.runBlocking
import kotlinx.io.Buffer
import love.yinlin.compose.image.ImageManager
import love.yinlin.compose.image.animated.AnimatedWebp
import love.yinlin.compose.image.animated.Gif
import love.yinlin.compose.image.animated.WebpInfo
import love.yinlin.compose.image.data.ImageConfiguration
import love.yinlin.compose.image.ico.Ico
import love.yinlin.compose.image.ico.IcoEntry
import love.yinlin.compose.image.ico.readIcoDib
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.image.core.ImageOptions
import love.yinlin.compose.image.core.ImageSize
import love.yinlin.compose.image.core.ImageContentKey
import love.yinlin.compose.image.livephoto.LivePhoto
import love.yinlin.compose.image.loader.ImageDiskCache
import love.yinlin.compose.image.loader.ImageRequest
import love.yinlin.compose.image.network.UrlImageInput
import love.yinlin.compose.image.standard.Base64ImageInput
import love.yinlin.compose.image.standard.BytesImageInput
import love.yinlin.compose.image.standard.FileImageInput
import love.yinlin.compose.image.standard.StreamImageInput
import love.yinlin.foundation.PlatformContext
import love.yinlin.foundation.fs.File
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian
import love.yinlin.media.DesktopVideoFrameReader
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import kotlin.io.encoding.Base64

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class ImageDecodeBenchmark {
    private lateinit var png: ImageSource
    private lateinit var ico: ImageSource
    private lateinit var filePng: ImageSource
    private lateinit var streamPng: ImageSource
    private lateinit var base64Png: ImageSource
    private lateinit var httpPng: ImageSource
    private lateinit var diskPng: ImageSource
    private lateinit var gif: ImageSource
    private lateinit var largeJpeg: ImageSource
    private lateinit var largePng: ImageSource
    private lateinit var largeWebp: ImageSource
    private lateinit var webp: ImageSource
    private lateinit var jpeg: ImageSource
    private lateinit var motionPhoto: ImageSource
    private lateinit var largeMotionPhoto: ImageSource
    private lateinit var zipMotionPhoto: ImageSource
    private lateinit var animatedWebpBytes: ByteArray
    private lateinit var diskKey: String
    private lateinit var dib: ByteArrayIO
    private lateinit var dibEntry: IcoEntry
    private lateinit var video: Path
    private lateinit var file: Path
    private lateinit var directory: Path
    private lateinit var server: HttpServer
    private val target = IntSize(64, 64)

    @Setup
    open fun prepare() {
        directory = Files.createTempDirectory("rachel-image-benchmark")
        synchronized(ImageManager) {
            if (!ImageManager.isReady) ImageManager.initialize(
                PlatformContext.Instance,
                appName = "RachelImageBenchmark",
                configuration = ImageConfiguration(cacheDirectory = File(directory.toString()), maxMemoryCacheBytes = 0, formats = [AnimatedWebp, Gif, Ico, LivePhoto]),
            )
        }
        val image = BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 ..< image.height) {
            for (x in 0 ..< image.width) image.setRGB(x, y, ((x + 128) shl 24) or (y shl 16) or (x shl 8) or (x xor y))
        }
        val bytes = ByteArrayOutputStream().apply { check(ImageIO.write(image, "png", this)) }.toByteArray()
        val icon = ByteArrayIO(22 + bytes.size).write {
            writeShort(2, 1, Endian.LITTLE)
            writeShort(4, 1, Endian.LITTLE)
            writeByte(6, 128.toByte())
            writeByte(7, 128.toByte())
            writeInt(14, bytes.size, Endian.LITTLE)
            writeInt(18, 22, Endian.LITTLE)
            writeByteArray(22, bytes)
        }
        png = ImageSource(BytesImageInput(bytes), ImageOptions.DisableAnimate)
        ico = ImageSource(BytesImageInput(icon), ImageOptions.DisableAnimate)
        file = Files.write(directory.resolve("image.png"), bytes)
        filePng = ImageSource(FileImageInput(File(file.toString())), ImageOptions.DisableAnimate)
        streamPng = ImageSource(StreamImageInput("benchmark-png") { Buffer().apply { write(bytes) } }, ImageOptions.DisableAnimate)
        base64Png = ImageSource(Base64ImageInput(Base64.encode(bytes)), ImageOptions.DisableAnimate)
        val videoBytes = fixture("live-photo-color-bars.mov")
        video = Files.write(directory.resolve("motion.mov"), videoBytes)
        val jpegImage = BufferedImage(128, 128, BufferedImage.TYPE_INT_RGB)
        jpegImage.createGraphics().apply {
            drawImage(image, 0, 0, null)
            dispose()
        }
        val jpegBytes = encode(jpegImage, "jpeg")
        jpeg = ImageSource(BytesImageInput(jpegBytes), ImageOptions.DisableAnimate)
        motionPhoto = ImageSource(BytesImageInput(jpegBytes + videoBytes), ImageOptions.DisableAnimate)
        val padding = ByteArrayIO(3 * 1024 * 1024).write {
            writeInt(0, size)
            writeString(4, "free")
        }
        largeMotionPhoto = ImageSource(BytesImageInput(jpegBytes + videoBytes + padding), ImageOptions.DisableAnimate)
        val zip = ByteArrayOutputStream()
        ZipOutputStream(zip).use { archive ->
            archive.putNextEntry(ZipEntry("cover.jpg"))
            archive.write(jpegBytes)
            archive.closeEntry()
            archive.putNextEntry(ZipEntry("motion.mov"))
            archive.write(videoBytes)
            archive.write(padding)
            archive.closeEntry()
        }
        zipMotionPhoto = ImageSource(BytesImageInput(zip.toByteArray()), ImageOptions.DisableAnimate)
        gif = ImageSource(BytesImageInput(encode(image, "gif")), ImageOptions.DisableAnimate)
        largeJpeg = ImageSource(BytesImageInput(fixture("large-image/thumbnail.jpg")), ImageOptions.DisableAnimate)
        largePng = ImageSource(BytesImageInput(fixture("large-image/thumbnail.png")), ImageOptions.DisableAnimate)
        largeWebp = ImageSource(BytesImageInput(fixture("large-image/thumbnail.webp")), ImageOptions.DisableAnimate)
        animatedWebpBytes = fixture("animated-webp.webp")
        webp = ImageSource(BytesImageInput(animatedWebpBytes))
        val side = 256
        val imageBytes = side * side * 4
        dib = ByteArrayIO(ByteArray(40 + imageBytes)).apply {
            writeInt(0, 40, Endian.LITTLE)
            writeInt(4, side, Endian.LITTLE)
            writeInt(8, side * 2, Endian.LITTLE)
            writeShort(12, 1, Endian.LITTLE)
            writeShort(14, 32, Endian.LITTLE)
            for (index in 0 ..< side * side) writeInt(40 + index * 4, 0xff604020.toInt() xor index, Endian.LITTLE)
        }
        dibEntry = IcoEntry(ImageSize(side, side), 32, 0, dib.size)

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/image.png") { exchange ->
                exchange.responseHeaders.set("Content-Type", "image/png")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            start()
        }
        val remote = UrlImageInput("http://127.0.0.1:${server.address.port}/image.png")
        httpPng = ImageSource(remote, ImageOptions.DisableAnimate.copy(diskCache = false))
        diskPng = ImageSource(remote, ImageOptions.DisableAnimate)
        diskKey = ImageRequest(diskPng).sourceKey(remote.cacheKey)
        runBlocking {
            val config = ImageManager.configuration
            val cache = ImageDiskCache(File(directory.toString()), config.maxDiskCacheBytes, config.maxSourceBytes)
            cache.write(diskKey, bytes)
        }
    }

    @TearDown
    open fun cleanup() {
        server.stop(0)
        ImageManager.shutdown()
        Files.deleteIfExists(file)
        Files.deleteIfExists(video)
        directory.toFile().deleteRecursively()
    }

    @Benchmark
    open fun decodePngThumbnail(): Int = runBlocking {
        ImageManager.load(png, target).size.width
    }

    @Benchmark
    open fun decodeIcoThumbnail(): Int = runBlocking {
        ImageManager.load(ico, target).size.width
    }

    @Benchmark
    open fun decodeFilePng(): Int = runBlocking { ImageManager.load(filePng, target).size.width }

    @Benchmark
    open fun decodeStreamPng(): Int = runBlocking { ImageManager.load(streamPng, target).size.width }

    @Benchmark
    open fun decodeBase64Png(): Int = runBlocking { ImageManager.load(base64Png, target).size.width }

    @Benchmark
    open fun decodeHttpPng(): Int = runBlocking { ImageManager.load(httpPng, target).size.width }

    @Benchmark
    open fun decodeDiskCachePng(): Int = runBlocking { ImageManager.load(diskPng, target).size.width }

    @Benchmark
    open fun decodeGif(): Int = runBlocking { ImageManager.load(gif, target).size.width }

    @Benchmark
    open fun decodeAnimatedWebp(): Int = runBlocking { ImageManager.load(webp, target).size.width }

    @Benchmark
    open fun decodeJpeg(): Int = runBlocking { ImageManager.load(jpeg, target).size.width }

    @Benchmark
    open fun decodeLargeJpegThumbnail(): Int = runBlocking { ImageManager.load(largeJpeg, IntSize(600, 338)).size.width }

    @Benchmark
    open fun decodeLargePngThumbnail(): Int = runBlocking { ImageManager.load(largePng, IntSize(600, 338)).size.width }

    @Benchmark
    open fun decodeLargeWebpThumbnail(): Int = runBlocking { ImageManager.load(largeWebp, IntSize(600, 338)).size.width }

    @Benchmark
    open fun decodeEmbeddedMotionPhotoCover(): Int = runBlocking { ImageManager.load(motionPhoto, target).size.width }

    @Benchmark
    open fun decodeLargeEmbeddedMotionPhotoCover(): Int = runBlocking { ImageManager.load(largeMotionPhoto, target).size.width }

    @Benchmark
    open fun decodeZipMotionPhotoCover(): Int = runBlocking { ImageManager.load(zipMotionPhoto, target).size.width }

    @Benchmark
    open fun parseAnimatedWebpMetadata(): WebpInfo = WebpInfo(animatedWebpBytes)

    @Benchmark
    open fun hashDiskCacheKey(): String = ImageContentKey.hash(diskKey)

    @Benchmark
    open fun decodeIcoDibPixels(): IntArray = readIcoDib(dib, dibEntry)

    @Benchmark
    open fun openAndReadFirstVideoFrame(): Int = runBlocking {
        DesktopVideoFrameReader.open(video.toString()).use { reader ->
            reader.frame(0).use { it.width }
        }
    }

    private fun fixture(name: String): ByteArray = checkNotNull(javaClass.getResourceAsStream("/$name")).use { it.readBytes() }

    private fun encode(image: BufferedImage, format: String): ByteArray = ByteArrayOutputStream().apply {
        check(ImageIO.write(image, format, this))
    }.toByteArray()
}
