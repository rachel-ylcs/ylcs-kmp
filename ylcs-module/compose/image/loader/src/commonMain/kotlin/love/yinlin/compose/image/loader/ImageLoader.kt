package love.yinlin.compose.image.loader

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import love.yinlin.concurrent.Lock
import love.yinlin.concurrent.Mutex
import love.yinlin.coroutines.Coroutines
import love.yinlin.coroutines.ioContext
import love.yinlin.coroutines.cpuContext
import love.yinlin.exception.catching
import love.yinlin.exception.catchingNull
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwing
import love.yinlin.foundation.fs.File
import love.yinlin.compose.image.core.ByteArrayImageResult
import love.yinlin.compose.image.core.ImageFetchContext
import love.yinlin.compose.image.core.ImageFormat
import love.yinlin.compose.image.core.ImageInput
import love.yinlin.compose.image.core.ImageInputResult
import love.yinlin.compose.image.standard.StandardImageFormats

class ImageLoader(
    private val readHttp: suspend (String, Map<String, String>, Int, (Long, Long?) -> Unit) -> ByteArray,
    formats: List<ImageFormat>,
    val configuration: ImageConfiguration,
    cacheDirectory: File?,
    private val openSession: (ImageRequest, suspend (Int, Int, Boolean, (ImageProgress) -> Unit) -> ImageInputResult, (ImageProgress) -> Unit) -> ImageDecodeSession,
) : AutoCloseable {
    private val formatRegistry = ImageFormatRegistry(StandardImageFormats.formats + formats)
    private val scope = CoroutineScope(SupervisorJob() + ioContext)
    private val lock = Lock()
    private val maintenance = Mutex()
    private val diskWrites = Mutex()
    private val memory = ImageMemoryCache(configuration.maxMemoryCacheBytes, configuration.maxDecodePixels)
    private val disk = cacheDirectory?.takeIf { configuration.maxDiskCacheBytes > 0L }?.let {
        ImageDiskCache(it, configuration.maxDiskCacheBytes, configuration.maxSourceBytes)
    }
    private val flights = mutableMapOf<String, ImageFlight<ByteArrayImageResult>>()
    private val outputs = mutableMapOf<String, ImageFlight<ImageResult>>()
    private val pendingWrites = mutableMapOf<String, ByteArray>()
    private var pendingWriteBytes = 0L
    private val maxPendingWriteBytes = minOf(configuration.maxDiskCacheBytes, configuration.maxSourceBytes.toLong() * 2)
    private val operations = Semaphore(6)
    private val memoryOperations = Semaphore(2)
    private val downloads = Semaphore(6)
    private val decodes = Semaphore(2)
    private var generation = 0L
    private var closed = false

    val cacheGeneration: Long get() = lock.synchronized { generation }
    val memoryCacheSize: Long get() = lock.synchronized { memory.size }

    /** Looks up a decoded result without fetching input or preparing an expensive key. */
    fun loadFromMemory(request: ImageRequest): ImageResult? {
        if (configuration.maxMemoryCacheBytes == 0L) return null
        val inputs = request.source.inputs
        if (inputs.isEmpty()) return null
        val key = inputKey(inputs) { it.preparedCacheKey } ?: return null
        val group = request.cacheGroup(request.sourceKey(key))
        val resultKey = request.resultKeyForGroup(group)
        return lock.synchronized { memory.get(resultKey, group, request) }
    }

    suspend fun load(request: ImageRequest, onProgress: ((ImageProgress) -> Unit)? = null): ImageResult {
        currentCoroutineContext().ensureActive()

        val sourceKey = sourceKey(request)
        val cacheGroup = request.cacheGroup(sourceKey)
        val resultKey = request.resultKeyForGroup(cacheGroup)

        lock.synchronized {
            check(!closed) { "ImageLoader is closed" }
            memory.get(resultKey, cacheGroup, request)
        }?.let { return it }
        val epoch = maintenance.with {
            lock.synchronized {
                check(!closed) { "ImageLoader is closed" }
                generation
            }
        }

        val flightKey = "$resultKey:${request.diskCache}:$epoch"

        val flight = lock.synchronized {
            check(!closed && generation == epoch) { "Image cache was cleared" }

            outputs.getOrPut(flightKey) {
                val progress = MutableStateFlow(ImageProgress())

                ImageFlight(scope.async(cpuContext, start = CoroutineStart.LAZY) {
                    withInputPermit(request) {
                        decode(request, cacheGroup, resultKey, epoch) { progress.value = it }
                    }
                }, progress)
            }.also { it.users++ }
        }

        return consumeFlight(flightKey, flight, outputs, onProgress)
    }

    private suspend inline fun <T> withInputPermit(request: ImageRequest, action: () -> T): T {
        // A screen can still display resident bytes while all ordinary slots are waiting for I/O.
        if (operations.tryAcquire()) return cleaning(action, operations::release)
        if (request.source.inputs.all { it.isInMemory } && memoryOperations.tryAcquire()) {
            return cleaning(action, memoryOperations::release)
        }
        return operations.withPermit(action)
    }

    private suspend fun sourceKey(request: ImageRequest): String {
        val inputs = request.source.inputs
        require(inputs.isNotEmpty())
        val key = inputKey(inputs) { it.preparedCacheKey }
            ?: Coroutines.cpu { checkNotNull(inputKey(inputs) { it.cacheKey }) }
        return request.sourceKey(key)
    }

    private inline fun inputKey(inputs: List<ImageInput>, keyFor: (ImageInput) -> String?): String? {
        if (inputs.size == 1) return keyFor(inputs[0])
        return buildString {
            append("bundle:")
            for (input in inputs) {
                val key = keyFor(input) ?: return null
                append(key.length).append(':').append(key)
            }
        }
    }

    private suspend fun decode(request: ImageRequest, cacheGroup: String, resultKey: String, epoch: Long, onProgress: (ImageProgress) -> Unit): ImageResult {
        lock.synchronized { memory.get(resultKey, cacheGroup, request) }?.let { return it }

        return throwing(::ImageDecodeException) {
            val session = openSession(request, { index, maxBytes, cacheEncoded, progress ->
                fetchInput(request.source.inputs[index], request, maxBytes, cacheEncoded, epoch, progress)
            }, onProgress)
            val result = cleaning({
                val format = checkNotNull(formatRegistry.detect(session)) { "Image format is not configured" }
                val data = decodes.withPermit { format.create().decode(session) }
                require(data.size.pixels <= configuration.maxDecodePixels && data.byteCount >= 0L) { "Invalid decoded image size" }
                ImageResult(data, format.cache, format.renderer)
            }, session::close)
            val cached = if (configuration.maxMemoryCacheBytes > 0) result.forCache() else null
            if (cached != null) {
                lock.synchronized {
                    if (generation == epoch && !closed) memory.put(resultKey, cacheGroup, cached)
                }
            }
            result
        }
    }

    private suspend fun fetchInput(
        input: ImageInput,
        request: ImageRequest,
        byteLimit: Int,
        cacheEncoded: Boolean,
        epoch: Long,
        onProgress: (ImageProgress) -> Unit,
    ): ImageInputResult = input.fetch(object : ImageFetchContext {
        override val maxBytes = byteLimit
        override fun progress(received: Long, total: Long?) = onProgress(ImageProgress(received, total))

        override suspend fun fetchHttp(url: String, headers: Map<String, String>): ByteArrayImageResult =
            acquireNetwork(request.sourceKey(input.cacheKey), url, headers, request.diskCache && cacheEncoded, byteLimit, epoch, onProgress)
    })

    private suspend fun acquireNetwork(
        key: String,
        url: String,
        headers: Map<String, String>,
        disk: Boolean,
        maxBytes: Int,
        epoch: Long,
        onProgress: (ImageProgress) -> Unit,
    ): ByteArrayImageResult {
        val flightKey = "$key:$disk:$maxBytes:$epoch"
        val flight = lock.synchronized {
            check(!closed && generation == epoch) { "Image cache was cleared" }
            flights.getOrPut(flightKey) {
                val progress = MutableStateFlow(ImageProgress())
                ImageFlight(scope.async(start = CoroutineStart.LAZY) {
                    downloads.withPermit {
                        fetchNetwork(key, url, headers, disk, maxBytes, epoch) { progress.value = it }
                    }
                }, progress)
            }.also { it.users++ }
        }
        return consumeFlight(flightKey, flight, flights, onProgress)
    }

    private suspend fun <T> consumeFlight(key: String, flight: ImageFlight<T>, active: MutableMap<String, ImageFlight<T>>, onProgress: ((ImageProgress) -> Unit)?): T = cleaning({
        if (onProgress == null) flight.result.await()
        else {
            coroutineScope {
                val observer = launch(start = CoroutineStart.UNDISPATCHED) {
                    flight.progress.collect { onProgress(it) }
                }

                val result = cleaning({ flight.result.await() }) { observer.cancelAndJoin() }

                onProgress(flight.progress.value)
                result
            }
        }
    }) {
        lock.synchronized {
            flight.users--

            if (flight.users == 0) {
                if (active[key] === flight) active.remove(key)
                flight.result.cancel()
            }
        }
    }

    private suspend fun fetchNetwork(
        key: String,
        url: String,
        headers: Map<String, String>,
        useDisk: Boolean,
        maxBytes: Int,
        epoch: Long,
        onProgress: (ImageProgress) -> Unit,
    ): ByteArrayImageResult {
        val storage = disk.takeIf { useDisk }
        val cached = if (storage != null) {
            lock.synchronized { pendingWrites[key] } ?: catchingNull { storage.read(key) }
        } else null
        if (cached != null) {
            require(cached.size <= maxBytes) { "Image response exceeds the byte budget" }
            return ByteArrayImageResult(cached)
        }

        val bytes = readHttp(url, headers, maxBytes) { received, total ->
            onProgress(ImageProgress(received, total))
        }

        if (storage != null) persistEncoded(storage, key, bytes, epoch)
        return ByteArrayImageResult(bytes)
    }

    private suspend fun persistEncoded(storage: ImageDiskCache, key: String, bytes: ByteArray, epoch: Long) {
        // Cache writes are best effort. Keep bytes available for other size variants until committed.
        val deferred = lock.synchronized {
            if (closed || generation != epoch || key in pendingWrites) return
            if (pendingWrites.size >= 8 || pendingWriteBytes + bytes.size > maxPendingWriteBytes) false
            else {
                pendingWrites[key] = bytes
                pendingWriteBytes += bytes.size
                true
            }
        }
        if (!deferred) {
            writeEncoded(storage, key, bytes, epoch)
            return
        }
        scope.launch {
            try {
                writeEncoded(storage, key, bytes, epoch)
            }
            finally {
                lock.synchronized {
                    if (generation == epoch && pendingWrites[key] === bytes) {
                        pendingWrites.remove(key)
                        pendingWriteBytes -= bytes.size
                    }
                }
            }
        }
    }

    private suspend fun writeEncoded(storage: ImageDiskCache, key: String, bytes: ByteArray, epoch: Long) = diskWrites.with {
        val current = lock.synchronized { generation == epoch && !closed }
        if (current) catching { storage.write(key, bytes) }
    }

    suspend fun clearCache() = maintenance.with {
        lock.synchronized {
            generation++

            for (flight in outputs.values) flight.result.cancel()

            outputs.clear()

            for (flight in flights.values) flight.result.cancel()

            flights.clear()
            pendingWrites.clear()
            pendingWriteBytes = 0L
            memory.clear()
        }

        Coroutines.wait {
            diskWrites.with { disk?.clear() }
        }
    }

    override fun close() {
        lock.synchronized {
            closed = true
            memory.clear()
            scope.cancel()
            outputs.clear()
            flights.clear()
            pendingWrites.clear()
            pendingWriteBytes = 0L
        }
    }
}
