package love.yinlin.benchmark.compression

import kotlinx.benchmark.*
import love.yinlin.encoding.convert
import love.yinlin.foundation.compression.Brotli
import love.yinlin.foundation.compression.CompressionCodec
import love.yinlin.foundation.compression.Deflate
import love.yinlin.foundation.compression.Gzip
import love.yinlin.foundation.compression.LZ4
import love.yinlin.foundation.compression.RLE
import love.yinlin.foundation.compression.Snappy
import love.yinlin.foundation.compression.XZ
import love.yinlin.foundation.compression.Zlib
import love.yinlin.foundation.compression.Zstandard
import kotlin.random.Random

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class CompressionBenchmark {
    @Param("Deflate", "Gzip", "Zlib", "LZ4", "Snappy", "RLE", "XZ", "Brotli", "Zstandard")
    var codecName: String = "Deflate"

    @Param("Text", "Random")
    var payload: String = "Text"

    companion {
        const val SIZE = 65536
        const val SENTENCE = "The quick brown fox jumps over the lazy dog. "
    }

    private var codec: CompressionCodec = Deflate()
    private var data: ByteArray = []
    private var packed: ByteArray = []
    private var target: ByteArray = []
    private var restored: ByteArray = []

    @Setup
    open fun prepare() {
        val instance = when (codecName) {
            "Gzip" -> Gzip()
            "Zlib" -> Zlib()
            "LZ4" -> LZ4()
            "Snappy" -> Snappy()
            "RLE" -> RLE()
            "XZ" -> XZ()
            "Brotli" -> Brotli()
            "Zstandard" -> Zstandard()
            else -> Deflate()
        }
        codec = instance
        data = if (payload == "Random") Random(1951).nextBytes(SIZE)
        else SENTENCE.repeat(SIZE / SENTENCE.length + 1).substring(0, SIZE).convert()
        packed = instance.compress(data)
        target = ByteArray(instance.maxCompressedSize(SIZE))
        restored = ByteArray(SIZE)
        check(instance.decompress(packed).contentEquals(data))
    }

    @Benchmark
    open fun compress(): ByteArray = codec.compress(data)

    @Benchmark
    open fun decompress(): ByteArray = codec.decompress(packed)

    @Benchmark
    open fun compressPlaceable(): Int = codec.compressPlaceable(data, target)

    @Benchmark
    open fun decompressPlaceable(): Int = codec.decompressPlaceable(packed, restored)
}
