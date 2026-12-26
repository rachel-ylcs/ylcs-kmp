package love.yinlin.compose.image.decoder

import love.yinlin.compose.image.livephoto.LivePhoto
import love.yinlin.compose.image.ico.Ico
import androidx.compose.runtime.Composable
import love.yinlin.compose.image.data.RasterImageData
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import love.yinlin.compose.image.ImageManager
import love.yinlin.compose.image.ImageLoadSession
import love.yinlin.compose.image.animated.AnimatedWebp
import love.yinlin.compose.image.data.ImageConfiguration
import love.yinlin.compose.image.loader.ImageLoader
import love.yinlin.compose.image.loader.ImageRequest
import love.yinlin.compose.image.loader.ImageResult
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.image.core.ImageInput
import love.yinlin.compose.image.core.ImageInputResult
import love.yinlin.compose.image.core.ImageFetchContext
import love.yinlin.compose.image.core.ImageFormat
import love.yinlin.compose.image.core.ImageProbe
import love.yinlin.compose.image.core.ImageDecoder
import love.yinlin.compose.image.core.ImageData
import love.yinlin.compose.image.core.ImageCache
import love.yinlin.compose.image.core.ImageSize
import love.yinlin.compose.image.core.ImageRender
import love.yinlin.compose.image.core.ImageRenderContext
import love.yinlin.foundation.PlatformContext
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import love.yinlin.compose.image.network.UrlImageInput
import love.yinlin.compose.image.standard.BytesImageInput

class DesktopImageFormatsTest {
    private val ImageResult.image get() = (data as RasterImageData).image
    private val ImageResult.animation get() = (data as? RasterImageData)?.animation

    @Test
    fun loadsTheFirstFrameOfAnimatedWebpWithoutAnAnimationFormat() = runTest {
        val bytes = checkNotNull(javaClass.getResourceAsStream("/animated-webp.webp")).use { it.readBytes() }
        val source = ImageSource(BytesImageInput(bytes))
        val result = ImageManager.loader.load(ImageRequest(source))

        assertEquals(IntSize(128, 96), result.size)
        assertEquals(IntSize(128, 96), IntSize(result.image.width, result.image.height))
        assertNull(result.animation)
    }

    @Test
    fun usesTheRegisteredAnimatedWebpFormatBeforeStandardWebp() = runTest {
        val bytes = checkNotNull(javaClass.getResourceAsStream("/animated-webp.webp")).use { it.readBytes() }
        val configuration = ImageConfiguration(maxDiskCacheBytes = 0, formats = [AnimatedWebp])
        val request = ImageRequest(ImageSource(BytesImageInput(bytes)), animated = true)
        ImageLoader({ _, _, _, _ -> error("Unexpected network request") }, configuration.formats, configuration, null) { current, fetch, progress ->
            ImageLoadSession(current, configuration.maxSourceBytes, configuration.maxDecodePixels, null, fetch, progress)
        }.use { loader ->
            assertNotNull(loader.load(request).animation)
            assertNull(loader.load(request.copy(animated = false)).animation)
        }
    }

    @Test
    fun customTextInputIsFetchedOnceAndClosedAfterItsFormatDecodesIt() = runTest {
        var opened = 0
        var closed = 0
        val input = object : ImageInput {
            override val cacheKey = "test:text-only"

            override suspend fun fetch(context: ImageFetchContext): ImageInputResult {
                opened++
                return object : ImageInputResult {
                    override suspend fun readString() = "<test-image/>"
                    override fun close() { closed++ }
                }
            }
        }
        val source = ImageSource(input)
        val result = ImageManager.loader.load(ImageRequest(source))
        assertEquals(ImageSize(1, 1), result.data.size)
        assertSame(TextFormat.renderer, result.renderer)
        assertEquals(1, opened)
        assertEquals(1, closed)
        assertFalse(ImageManager.loader.load(ImageRequest(source)).isMemoryCacheHit)
        assertEquals(2, opened)
        assertEquals(2, closed)
    }

    @Test
    fun loadsIcoThroughNormalEntryAndKeepsSizeVariantsInCache() = runTest {
        val small = cover("png", 16, Color.RED)
        val large = cover("png", 32, Color.BLUE)
        val source = ImageSource(BytesImageInput(ByteArrayIO(38 + small.size + large.size).write {
            writeShort(2, 1, Endian.LITTLE)
            writeShort(4, 2, Endian.LITTLE)
            writeByte(6, 16)
            writeByte(7, 16)
            writeInt(14, small.size, Endian.LITTLE)
            writeInt(18, 38, Endian.LITTLE)
            writeByte(22, 32)
            writeByte(23, 32)
            writeInt(30, large.size, Endian.LITTLE)
            writeInt(34, 38 + small.size, Endian.LITTLE)
            writeByteArray(38, small)
            writeByteArray(38 + small.size, large)
        }))
        val loader = ImageManager.loader
        val smallRequest = ImageRequest(source, targetSize = IntSize(16, 16))
        val first = loader.load(smallRequest)
        assertEquals(IntSize(32, 32), first.originalSize)
        assertEquals(IntSize(16, 16), first.size)
        assertEquals(Color.RED.rgb, pixel(first.image))
        assertTrue(loader.load(smallRequest).isMemoryCacheHit)
        val full = loader.load(ImageRequest(source))
        assertEquals(IntSize(32, 32), full.size)
        assertEquals(Color.BLUE.rgb, pixel(full.image))
        val smaller = loader.load(smallRequest.copy(targetSize = IntSize(12, 12)))
        assertEquals(Color.RED.rgb, pixel(smaller.image))
        assertFalse(smaller.isMemoryCacheHit)
    }

    @Test
    fun dibIcoPublishesTransparentPixelsThroughThePlatformBitmap() = runTest {
        val ico = ByteArrayIO(74).write {
            writeShort(2, 1, Endian.LITTLE)
            writeShort(4, 1, Endian.LITTLE)
            writeByte(6, 2)
            writeByte(7, 1)
            writeShort(12, 32, Endian.LITTLE)
            writeInt(14, 52, Endian.LITTLE)
            writeInt(18, 22, Endian.LITTLE)
            writeInt(22, 40, Endian.LITTLE)
            writeInt(26, 2, Endian.LITTLE)
            writeInt(30, 2, Endian.LITTLE)
            writeShort(34, 1, Endian.LITTLE)
            writeShort(36, 32, Endian.LITTLE)
            writeInt(62, 0x00ff0000, Endian.LITTLE)
            writeInt(66, 0x000000ff, Endian.LITTLE)
            writeByte(70, 0x40)
        }
        val image = ImageManager.loader.load(ImageRequest(ImageSource(BytesImageInput(ico)))).image
        val pixels = IntArray(2)
        image.readPixels(pixels)
        assertEquals(Color.RED.rgb, pixels[0])
        assertEquals(0, pixels[1])
    }

    @Test
    fun decodesRealVideoFramesAndPreservesCoverForPairedAndEmbeddedMotionPhotos() = runTest {
        val jpeg = cover("jpeg", 32, Color.GREEN)
        val video = liveVideo()
        val sources: List<ImageSource> = [ImageSource([BytesImageInput(jpeg), BytesImageInput(video)]), ImageSource(BytesImageInput(jpeg + video))]
        for (source in sources) {
            val loader = ImageManager.loader
            val request = ImageRequest(source, targetSize = IntSize(16, 16))
            val still = loader.load(request.copy(animated = false))
            assertNull(still.animation)
            val result = loader.load(request)
            assertEquals(pixel(still.image), pixel((result.data as RasterImageData).image))
            val animation = assertNotNull((result.data as? RasterImageData)?.animation)
            withContext(Dispatchers.Default) {
                animation.openDecoder().use { decoder ->
                    assertEquals(IntSize(16, 16), decoder.size)
                    assertEquals(0, decoder.repeatCount)
                    val red = pixel(decoder.frame(1))
                    val blue = pixel(decoder.frame(9))
                    animation.openDecoder().use { second ->
                        assertEquals(red, pixel(second.frame(1)))
                    }
                    assertTrue((red ushr 16 and 255) > 180 && (red and 255) < 60, "Expected red video frame, got ${red.toUInt().toString(16)}")
                    assertTrue((blue and 255) > 180 && (blue ushr 16 and 255) < 60, "Expected blue video frame, got ${blue.toUInt().toString(16)}")
                    assertEquals(pixel((result.data as RasterImageData).image), pixel(decoder.frame(decoder.durations.lastIndex)))
                }
            }
        }
    }

    @Test
    fun loadsSocialPhotoAndVideoUrlsAsOneSourceAndSkipsVideoForStaticJpeg() = runTest {
        val jpeg = cover("jpeg", 32, Color.GREEN)
        val video = liveVideo("mp4")
        val videoRequests = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/cover") { exchange ->
            exchange.sendResponseHeaders(200, jpeg.size.toLong())
            exchange.responseBody.use { it.write(jpeg) }
        }
        server.createContext("/motion") { exchange ->
            if (exchange.requestHeaders.getFirst("X-Test-Media") == "motion") {
                videoRequests.incrementAndGet()
                exchange.sendResponseHeaders(200, video.size.toLong())
                exchange.responseBody.use { it.write(video) }
            }
            else exchange.use { it.sendResponseHeaders(403, -1L) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}"
            val photo = UrlImageInput("$url/cover")
            val motion = UrlImageInput("$url/motion", mapOf("X-Test-Media" to "motion"))
            val request = ImageRequest(ImageSource([photo, motion]), diskCache = false)
            val loader = ImageManager.loader
            assertNull(loader.load(request.copy(animated = false)).animation)
            assertEquals(0, videoRequests.get())
            val result = loader.load(request)
            assertNotNull((result.data as? RasterImageData)?.animation)
            assertFalse(result.isMemoryCacheHit)
            assertEquals(1, videoRequests.get())
            assertTrue(loader.load(request).isMemoryCacheHit)
            assertEquals(1, videoRequests.get())
        }
        finally {
            server.stop(0)
        }
    }

    @Test
    fun retainsTheStillImageWhenThePairedVideoCannotBeDecoded() = runTest {
        val source = ImageSource([BytesImageInput(cover("jpeg", 16, Color.GREEN)), BytesImageInput(byteArrayOf(7, 8, 9))])
        val result = ImageManager.loader.load(ImageRequest(source))
        assertEquals(IntSize(16, 16), result.size)
        assertNull((result.data as? RasterImageData)?.animation)
        assertTrue((pixel((result.data as RasterImageData).image) ushr 8 and 255) > 180)
    }

    private fun cover(type: String, side: Int, color: Color): ByteArray {
        val image = BufferedImage(side, side, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.color = color
        graphics.fillRect(0, 0, side, side)
        graphics.dispose()
        return ByteArrayOutputStream().apply { check(ImageIO.write(image, type, this)) }.toByteArray()
    }

    private fun pixel(image: ImageBitmap): Int = IntArray(1).also { image.readPixels(it, width = 1, height = 1) }[0]

    private fun liveVideo(extension: String = "mov"): ByteArray =
        checkNotNull(javaClass.getResourceAsStream("/live-photo-color-bars.$extension")).use { it.readBytes() }

    private companion object {
        init {
            val context = PlatformContext.Instance
            ImageManager.initialize(
                context,
                appName = "RachelImageTest",
                configuration = ImageConfiguration(maxDiskCacheBytes = 0, formats = [LivePhoto, Ico, TextFormat]),
            )
        }
    }
}

private object TextFormat : ImageFormat {
    override val renderer = object : ImageRender {
        @Composable
        override fun render(data: ImageData, context: ImageRenderContext) {}
    }

    override val cache = object : ImageCache {
        override fun store(data: ImageData): ImageData? = null
    }

    override suspend fun detect(probe: ImageProbe): Boolean =
        probe.source.inputs.size == 1 && probe.input(0).readString() == "<test-image/>"

    override fun create(): ImageDecoder = ImageDecoder { context ->
        check(context.input(0).readString() == "<test-image/>")
        object : ImageData {
            override val size = ImageSize(1, 1)
            override val originalSize = size
            override val byteCount = 0L
        }
    }
}
