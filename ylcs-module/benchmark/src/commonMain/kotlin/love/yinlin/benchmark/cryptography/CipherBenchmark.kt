package love.yinlin.benchmark.cryptography

import kotlinx.benchmark.*
import love.yinlin.encoding.convert
import love.yinlin.foundation.cryptography.AES
import love.yinlin.foundation.cryptography.Cipher
import love.yinlin.foundation.cryptography.RC4
import love.yinlin.foundation.cryptography.XChaCha20

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class CipherBenchmark {
    @Param("AES", "RC4", "XChaCha20")
    var cipherName: String = "AES"

    private companion object {
        const val SIZE = 65536
        const val SENTENCE = "The quick brown fox jumps over the lazy dog. "
        val AES_KEY: ByteArray = ByteArray(32) { (it + 1).toByte() }
        val RC4_KEY: ByteArray = ByteArray(16) { (it * 7 + 3).toByte() }
        val CHACHA_KEY: ByteArray = ByteArray(32) { (it * 11 + 5).toByte() }
    }

    private var cipher: Cipher = AES(AES_KEY)
    private var data: ByteArray = ByteArray(0)
    private var encrypted: ByteArray = ByteArray(0)

    @Setup
    open fun prepare() {
        cipher = when (cipherName) {
            "RC4" -> RC4(RC4_KEY)
            "XChaCha20" -> XChaCha20(CHACHA_KEY)
            else -> AES(AES_KEY)
        }
        data = SENTENCE.repeat(SIZE / SENTENCE.length + 1).substring(0, SIZE).convert()
        encrypted = cipher.encode(data)
    }

    @Benchmark
    open fun encode(): Int = cipher.encode(data).size

    @Benchmark
    open fun decode(): Int = cipher.decode(encrypted).size
}
