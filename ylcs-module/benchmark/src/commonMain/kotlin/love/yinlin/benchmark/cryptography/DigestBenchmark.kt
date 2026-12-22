package love.yinlin.benchmark.cryptography

import kotlinx.benchmark.*
import love.yinlin.encoding.convert
import love.yinlin.foundation.cryptography.MD5
import love.yinlin.foundation.cryptography.SHA2
import love.yinlin.foundation.cryptography.SHA3
import love.yinlin.foundation.cryptography.SM3
import love.yinlin.foundation.cryptography.Murmur3Base26Digest

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class DigestBenchmark {
    @Param("MD5", "SHA2", "SHA3", "SM3", "Murmur3Base26Digest")
    var digestName: String = "MD5"

    @Param("1024", "65536")
    var size: Int = 1024

    companion {
        const val SENTENCE = "The quick brown fox jumps over the lazy dog. "
    }

    private val md5 = MD5()
    private val sha2 = SHA2()
    private val sha3 = SHA3()
    private val sm3 = SM3()

    private var text: String = ""
    private var bytes: ByteArray = ByteArray(0)

    @Setup
    open fun prepare() {
        text = SENTENCE.repeat(size / SENTENCE.length + 1).substring(0, size)
        bytes = text.convert()
    }

    @Benchmark
    open fun encode(): Int = when (digestName) {
        "SHA2" -> sha2.encode(bytes).size
        "SHA3" -> sha3.encode(bytes).size
        "SM3" -> sm3.encode(bytes).size
        "Murmur3Base26Digest" -> Murmur3Base26Digest.encode(text).length
        else -> md5.encode(bytes).size
    }
}
