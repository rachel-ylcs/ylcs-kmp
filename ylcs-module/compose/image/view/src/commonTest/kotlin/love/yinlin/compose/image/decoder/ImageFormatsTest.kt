package love.yinlin.compose.image.decoder

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.io.files.SystemTemporaryDirectory
import love.yinlin.compose.image.ImageLoadSession
import love.yinlin.compose.image.core.ByteArrayImageResult
import love.yinlin.compose.image.core.ImageCache
import love.yinlin.compose.image.core.ImageContentKey
import love.yinlin.compose.image.core.ImageData
import love.yinlin.compose.image.core.ImageDecoder
import love.yinlin.compose.image.core.ImageFetchContext
import love.yinlin.compose.image.core.ImageFormat
import love.yinlin.compose.image.core.ImageInput
import love.yinlin.compose.image.core.ImageInputResult
import love.yinlin.compose.image.core.ImageProbe
import love.yinlin.compose.image.core.ImageRender
import love.yinlin.compose.image.core.ImageRenderContext
import love.yinlin.compose.image.core.ImageSize
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.image.data.ImageConfiguration
import love.yinlin.compose.image.data.RasterImageData
import love.yinlin.compose.image.ico.Ico
import love.yinlin.compose.image.livephoto.LivePhoto
import love.yinlin.compose.image.loader.ImageDiskCache
import love.yinlin.compose.image.loader.ImageLoader
import love.yinlin.compose.image.loader.ImageRequest
import love.yinlin.compose.image.loader.ImageResult
import love.yinlin.compose.image.network.UrlImageInput
import love.yinlin.compose.image.standard.BytesImageInput
import love.yinlin.compose.image.svg.Svg
import love.yinlin.concurrent.atomic
import love.yinlin.foundation.fs.File
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian
import love.yinlin.platform.Platform
import love.yinlin.platform.platform
import kotlin.io.encoding.Base64
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ImageFormatsTest {
    private val loader = createLoader(ImageConfiguration(maxDiskCacheBytes = 0, formats = [Svg, LivePhoto, Ico, TextFormat]))
    private val ImageResult.image get() = (data as RasterImageData).image
    private val ImageResult.animation get() = (data as? RasterImageData)?.animation

    @AfterTest
    fun closeLoader() = loader.close()

    @Test
    fun registeredSvgFormatReusesTheVectorAcrossTargetSizes() = runTest {
        val bytes = "<svg viewBox='0 0 24 12'/>".encodeToByteArray()
        val source = ImageSource(BytesImageInput(bytes))
        val first = loader.load(ImageRequest(source, targetSize = IntSize(12, 6)))
        val second = loader.load(ImageRequest(source, targetSize = IntSize(120, 60)))
        assertSame(Svg.renderer, first.renderer)
        assertEquals(ImageSize(24, 12), first.data.originalSize)
        assertSame(first.data, second.data)
    }

    @Test
    fun residentImageCanDecodeWhileOrdinarySlotsWaitForInputs() = runTest {
        val bytes = "<svg viewBox='0 0 16 16'/>".encodeToByteArray()
        val started = List(6) { CompletableDeferred<Unit>() }
        val release = CompletableDeferred<Unit>()
        val waiting = started.mapIndexed { index, signal ->
            async {
                val input = object : ImageInput {
                    override val cacheKey = "blocked-image-$index"
                    override suspend fun fetch(context: ImageFetchContext): ImageInputResult {
                        signal.complete(Unit)
                        release.await()
                        return ByteArrayImageResult(bytes)
                    }
                }
                loader.load(ImageRequest(ImageSource(input)))
            }
        }
        try {
            withContext(Dispatchers.Default) { withTimeout(5000) { started.awaitAll() } }
            val loaded = withContext(Dispatchers.Default) {
                withTimeout(2000) { loader.load(ImageRequest(ImageSource(BytesImageInput(bytes)))) }
            }
            assertEquals(IntSize(16, 16), loaded.size)
            assertSame(Svg.renderer, loaded.renderer)
            assertTrue(waiting.none { it.isCompleted })
        }
        finally { release.complete(Unit) }
        assertEquals(6, waiting.awaitAll().size)
    }

    @Test
    fun sizeVariantsReuseDownloadedBytesAndClearInvalidatesTheirDiskWrite() = runBitmapTest {
        val bytes = greenPng32
        withTestDirectory { directory ->
            val configuration = ImageConfiguration(maxMemoryCacheBytes = 0, cacheDirectory = directory)
            val fetches = atomic(0)
            val source = ImageSource(UrlImageInput("https://image.test/deferred.png"))
            createLoader(configuration) { _, _, _, _ ->
                fetches.incrementAndGet()
                bytes
            }.use { loader ->
                assertEquals(IntSize(16, 16), loader.load(ImageRequest(source, targetSize = IntSize(16, 16))).size)
                assertEquals(IntSize(8, 8), loader.load(ImageRequest(source, targetSize = IntSize(8, 8))).size)
                assertEquals(1, fetches.value)
                loader.clearCache()
                assertEquals(0xff00ff00.toInt(), pixel(loader.load(ImageRequest(source)).image))
                assertEquals(2, fetches.value)
                loader.clearCache()
            }
        }
    }

    @Test
    fun diskCacheMissesAndDiscardsMalformedRecords() = runTest {
        withTestDirectory { directory ->
            val cache = ImageDiskCache(directory, maxBytes = 1024, maxSourceBytes = 256)
            val key = "test:image"
            assertNull(cache.read(key))
            cache.write(key, byteArrayOf(1, 2, 3))
            assertContentEquals(byteArrayOf(1, 2, 3), cache.read(key))
            val record = File(directory, "rachel-image", ImageContentKey.hash(key))
            assertTrue(record.writeByteArray(byteArrayOf(0, 1)))
            assertNull(cache.read(key))
            assertFalse(record.exists())
        }
    }

    @Test
    fun aCancelledConsumerDoesNotDiscardTheSharedLoadAndItsCacheResult() = runTest {
        val bytes = "<svg viewBox='0 0 16 16'/>".encodeToByteArray()
        val opened = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val fetches = atomic(0)
        val input = object : ImageInput {
            override val cacheKey = "test:coalesced-load"
            override val preparedCacheKey get() = cacheKey

            override suspend fun fetch(context: ImageFetchContext): ImageInputResult {
                fetches.incrementAndGet()
                opened.complete(Unit)
                release.await()
                return object : ImageInputResult {
                    override suspend fun readByteArray() = bytes
                }
            }
        }
        val request = ImageRequest(ImageSource(input))
        assertNull(loader.loadFromMemory(request))
        val cancelled = async(start = CoroutineStart.UNDISPATCHED) { loader.load(request) }
        opened.await()
        val active = async(start = CoroutineStart.UNDISPATCHED) { loader.load(request) }
        cancelled.cancelAndJoin()
        release.complete(Unit)

        val result = active.await()
        val cached = assertNotNull(loader.loadFromMemory(request))
        assertEquals(1, fetches.value)
        assertTrue(cached.isMemoryCacheHit)
        assertSame(result.data, cached.data)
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
        val result = loader.load(ImageRequest(source))
        assertEquals(ImageSize(1, 1), result.data.size)
        assertSame(TextFormat.renderer, result.renderer)
        assertEquals(1, opened)
        assertEquals(1, closed)
        assertFalse(loader.load(ImageRequest(source)).isMemoryCacheHit)
        assertEquals(2, opened)
        assertEquals(2, closed)
    }

    @Test
    fun sharesTheRasterPrefixAcrossDetectorsAndKeepsTheOriginalBytesForDecode() = runBitmapTest {
        val png = bluePng16
        var prefixReads = 0
        val input = object : ImageInput {
            override val cacheKey = "test:shared-raster-prefix"

            override suspend fun fetch(context: ImageFetchContext) = object : ImageInputResult {
                override val byteCount = png.size.toLong()
                override suspend fun readByteArray() = png
                override suspend fun readPrefix(maxBytes: Int): ByteArray {
                    prefixReads++
                    return png.copyOf(minOf(png.size, maxBytes))
                }
            }
        }

        val result = loader.load(ImageRequest(ImageSource(input)))
        assertEquals(0xff0000ff.toInt(), pixel(result.image))
        assertEquals(1, prefixReads)
    }

    @Test
    fun loadsIcoThroughNormalEntryAndKeepsSizeVariantsInCache() = runBitmapTest {
        val small = redPng16
        val large = bluePng32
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
        val smallRequest = ImageRequest(source, targetSize = IntSize(16, 16))
        val first = loader.load(smallRequest)
        assertEquals(IntSize(32, 32), first.originalSize)
        assertEquals(IntSize(16, 16), first.size)
        assertEquals(0xffff0000.toInt(), pixel(first.image))
        assertTrue(loader.load(smallRequest).isMemoryCacheHit)
        val full = loader.load(ImageRequest(source))
        assertEquals(IntSize(32, 32), full.size)
        assertEquals(0xff0000ff.toInt(), pixel(full.image))
        val smaller = loader.load(smallRequest.copy(targetSize = IntSize(12, 12)))
        assertEquals(0xffff0000.toInt(), pixel(smaller.image))
        assertFalse(smaller.isMemoryCacheHit)
    }

    @Test
    fun dibIcoPublishesTransparentPixelsThroughThePlatformBitmap() = runBitmapTest {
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
        val image = loader.load(ImageRequest(ImageSource(BytesImageInput(ico)))).image
        val pixels = IntArray(2)
        image.readPixels(pixels)
        assertEquals(0xffff0000.toInt(), pixels[0])
        assertEquals(0, pixels[1])
    }

    @Test
    fun retainsTheStillImageWhenThePairedVideoCannotBeDecoded() = runBitmapTest {
        val videoReads = atomic(0)
        val video = object : ImageInput {
            override val cacheKey = "test:invalid-motion"
            override suspend fun fetch(context: ImageFetchContext): ImageInputResult {
                videoReads.incrementAndGet()
                return ByteArrayImageResult(byteArrayOf(7, 8, 9))
            }
        }
        val source = ImageSource([BytesImageInput(greenPng32), video])
        val request = ImageRequest(source, targetSize = IntSize(16, 16))
        val still = loader.load(request.copy(animated = false))
        assertNull(still.animation)
        assertEquals(0, videoReads.value)

        val result = loader.load(request.copy(animated = true))
        assertEquals(IntSize(16, 16), result.size)
        assertNull(result.animation)
        assertEquals(0xff00ff00.toInt(), pixel(result.image))
        assertEquals(1, videoReads.value)
    }

    private fun runBitmapTest(block: suspend TestScope.() -> Unit) = runTest {
        // Android host tests run without the framework bitmap and video implementations.
        if (platform != Platform.Android) block()
    }

    private fun createLoader(
        configuration: ImageConfiguration,
        readHttp: suspend (String, Map<String, String>, Int, (Long, Long?) -> Unit) -> ByteArray = { _, _, _, _ -> error("Unexpected network request") },
    ): ImageLoader = ImageLoader(readHttp, configuration.formats, configuration, configuration.cacheDirectory) { request, fetch, progress ->
        ImageLoadSession(request, configuration.maxSourceBytes, configuration.maxDecodePixels, configuration.cacheDirectory, fetch, progress)
    }

    private suspend fun withTestDirectory(block: suspend (File) -> Unit) {
        val root = if (platform in Platform.Web) File("/") else File(SystemTemporaryDirectory.toString())
        val directory = File(root, "rachel-image-test-${Random.nextLong().toULong()}")
        directory.mkdir()
        try { block(directory) }
        finally { directory.deleteRecursively() }
    }

    private fun pixel(image: ImageBitmap): Int = IntArray(1).also { image.readPixels(it, width = 1, height = 1) }[0]

    private companion object {
        private val redPng16 = Base64.decode("iVBORw0KGgoAAAANSUhEUgAAABAAAAAQCAIAAACQkWg2AAAAF0lEQVR4nGP4z8BAEiJN9aiGUQ1DSgMAkPn/Afnh+ngAAAAASUVORK5CYII=")
        private val bluePng16 = Base64.decode("iVBORw0KGgoAAAANSUhEUgAAABAAAAAQCAIAAACQkWg2AAAAFUlEQVR4nGNgYPhPIhrVMKph2GoAAJLb/wFh5Z4RAAAAAElFTkSuQmCC")
        private val bluePng32 = Base64.decode("iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAIAAAD8GO2jAAAAJklEQVR4nO3NsQkAAAjAsP7/tF7hIASyp5pjAoFAIBAIBAKB4EmwOkv8Lm7+zY4AAAAASUVORK5CYII=")
        private val greenPng32 = Base64.decode("iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAIAAAD8GO2jAAAAJklEQVR4nO3NsQkAAAjAsP7/tF7hIASyp6ZbAoFAIBAIBAKB4EuwNof8LkGrxSIAAAAASUVORK5CYII=")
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
