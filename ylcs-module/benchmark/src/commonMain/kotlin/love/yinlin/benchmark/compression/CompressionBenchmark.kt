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

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class CompressionBenchmark {
    @Param("Deflate", "Gzip", "Zlib", "LZ4", "Snappy", "RLE", "XZ", "Brotli", "Zstandard")
    var codecName: String = "Deflate"

    companion {
        const val SIZE = 65536
        const val SENTENCE = "The quick brown fox jumps over the lazy dog. "
    }

    private var codec: CompressionCodec = Deflate()
    private var data: ByteArray = []
    private var packed: ByteArray = []
    private var target: ByteArray = []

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
        data = SENTENCE.repeat(SIZE / SENTENCE.length + 1).substring(0, SIZE).convert()
        packed = instance.compress(data)
        target = ByteArray(instance.maxCompressedSize(SIZE))
    }

    @Benchmark
    open fun compress(): Int = codec.compress(data).size

    @Benchmark
    open fun decompress(): Int = codec.decompress(packed).size

    @Benchmark
    open fun compressPlaceable(): Int = codec.compressPlaceable(data, target)
}
