package love.yinlin.benchmark.compose

import androidx.compose.foundation.layout.size
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.sun.net.httpserver.HttpServer
import kotlinx.benchmark.*
import kotlinx.coroutines.runBlocking
import love.yinlin.compose.image.ImageManager
import love.yinlin.compose.image.core.ByteArrayImageResult
import love.yinlin.compose.image.core.ImageFetchContext
import love.yinlin.compose.image.core.ImageOptions
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.image.data.ImageConfiguration
import love.yinlin.compose.image.data.ImageLoadStatus
import love.yinlin.compose.image.loader.ImageDiskCache
import love.yinlin.compose.image.loader.ImageRequest
import love.yinlin.compose.image.network.HttpImageReader
import love.yinlin.compose.image.network.UrlImageInput
import love.yinlin.compose.image.standard.BytesImageInput
import love.yinlin.compose.image.standard.FileImageInput
import love.yinlin.compose.ui.image.BasicImage
import love.yinlin.compose.ui.image.ImagePlaceholder
import love.yinlin.compose.ui.image.ImageState
import love.yinlin.foundation.NetClient
import love.yinlin.foundation.PlatformContext
import love.yinlin.foundation.buildFileClient
import love.yinlin.foundation.fs.File
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.impl.use
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO

@OptIn(ExperimentalComposeUiApi::class)
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class ImageFirstPaintBenchmark {
    private val side = 64
    private val maxBytes = 4 * 1024 * 1024
    private val options = ImageOptions(animated = false, fadeIn = false)
    private val placeholder = ImagePlaceholder(DpSize(side.dp, side.dp), loading = {}, error = {}, empty = {})
    private val fetchContext = object : ImageFetchContext {
        override val maxBytes = this@ImageFirstPaintBenchmark.maxBytes
        override fun progress(received: Long, total: Long?) {}
        override suspend fun fetchHttp(url: String, headers: Map<String, String>): ByteArrayImageResult = error("Not a file")
    }
    private lateinit var directory: Path
    private lateinit var file: FileImageInput
    private lateinit var bytes: ImageSource
    private lateinit var local: ImageSource
    private lateinit var network: ImageSource
    private lateinit var disk: ImageSource
    private lateinit var encodedCache: ImageDiskCache
    private lateinit var key: String
    private lateinit var url: String
    private lateinit var server: HttpServer
    private lateinit var client: NetClient
    private lateinit var reader: HttpImageReader
    private lateinit var scene: ImageComposeScene
    private var coldRequest = 0L

    @Setup
    open fun prepare() {
        val image = BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 ..< image.height) {
            for (x in 0 ..< image.width) image.setRGB(x, y, ((x + 128) shl 24) or (y shl 16) or (x shl 8) or (x xor y))
        }
        val png = ByteArrayOutputStream().apply { check(ImageIO.write(image, "png", this)) }.toByteArray()
        directory = Files.createTempDirectory("rachel-image-first-paint")
        file = FileImageInput(File(Files.write(directory.resolve("cover.png"), png).toString()))
        bytes = ImageSource(BytesImageInput(png), options)
        local = ImageSource(file, options)
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/cover.png") { exchange ->
                exchange.responseHeaders.set("Content-Type", "image/png")
                exchange.sendResponseHeaders(200, png.size.toLong())
                exchange.responseBody.use { it.write(png) }
            }
            start()
        }
        url = "http://127.0.0.1:${server.address.port}/cover.png"
        // 另一个 URL 没有 HTTP 路由，保证磁盘用例命中磁盘而非回退下载。
        val diskInput = UrlImageInput("http://127.0.0.1:${server.address.port}/encoded-only.png")
        disk = ImageSource(diskInput, options)
        network = ImageSource(UrlImageInput(url), options.copy(diskCache = false))
        val configuration = ImageConfiguration(cacheDirectory = File(directory.toString()), maxMemoryCacheBytes = 0, maxSourceBytes = maxBytes)
        key = ImageRequest(disk).sourceKey(diskInput.cacheKey)
        encodedCache = ImageDiskCache(requireNotNull(configuration.cacheDirectory), configuration.maxDiskCacheBytes, maxBytes)
        runBlocking { encodedCache.write(key, png) }
        client = buildFileClient()
        reader = HttpImageReader(client.delegate)
        ImageManager.initialize(PlatformContext.Instance, "RachelImageFirstPaintBenchmark", configuration)
        scene = ImageComposeScene(side, side)
        paint(bytes, verifyPixels = true)
    }

    @TearDown
    open fun cleanup() {
        scene.close()
        ImageManager.shutdown()
        client.close()
        server.stop(0)
        directory.toFile().deleteRecursively()
    }

    @Benchmark
    open fun readLocalBytes(): Int = runBlocking { requireNotNull(file.fetch(fetchContext).readByteArray()).size }

    @Benchmark
    open fun readHttpBytes(): Int = runBlocking { reader.read(url, emptyMap(), maxBytes) { _, _ -> }.size }

    @Benchmark
    open fun readDiskBytes(): Int = runBlocking { requireNotNull(encodedCache.read(key)).size }

    @Benchmark
    open fun decodeBytes(): Int = runBlocking { ImageManager.load(bytes, IntSize(side, side)).size.width }

    @Benchmark
    open fun paintBytes(): Int = paint(bytes)

    @Benchmark
    open fun paintFile(): Int = paint(local)

    @Benchmark
    open fun paintNetwork(): Int = paint(network)

    @Benchmark
    open fun paintNetworkWithColdDiskCache(): Int = paint(ImageSource(network.inputs, options.copy(key = "cold-${coldRequest++}")))

    @Benchmark
    open fun paintDiskHit(): Int = paint(disk)

    private fun paint(source: ImageSource, verifyPixels: Boolean = false): Int {
        val state = ImageState()
        scene.setContent { BasicImage(source, Modifier.size(side.dp), state, placeholder = placeholder) }
        scene.render(System.nanoTime()).close()
        val deadline = System.nanoTime() + 5_000_000_000L
        while (state.status != ImageLoadStatus.Success) {
            check(state.status != ImageLoadStatus.Error) { "Image failed to load: ${state.error}" }
            check(System.nanoTime() < deadline) { "Image did not load" }
            Thread.yield()
        }
        return scene.render(System.nanoTime()).use {
            if (verifyPixels) Bitmap.makeFromImage(it).use { bitmap -> check(bitmap.getColor(side / 2, side / 2) ushr 24 > 0) }
            it.width
        }
    }
}
