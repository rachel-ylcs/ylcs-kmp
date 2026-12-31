package love.yinlin.benchmark.compression

import kotlinx.benchmark.*
import love.yinlin.encoding.convert
import love.yinlin.foundation.compression.brotli.Brotli
import love.yinlin.foundation.compression.CompressionCodec
import love.yinlin.foundation.compression.deflate.Deflate
import love.yinlin.foundation.compression.gzip.Gzip
import love.yinlin.foundation.compression.lz4.LZ4
import love.yinlin.foundation.compression.rle.RLE
import love.yinlin.foundation.compression.snappy.Snappy
import love.yinlin.foundation.compression.xz.XZ
import love.yinlin.foundation.compression.zlib.Zlib
import love.yinlin.foundation.compression.zstandard.Zstandard
import kotlin.random.Random

@State(Scope.Benchmark)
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
