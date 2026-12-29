package love.yinlin.benchmark.cryptography

import kotlinx.benchmark.*
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import love.yinlin.encoding.convert
import love.yinlin.foundation.cryptography.AES
import love.yinlin.foundation.cryptography.Cipher
import love.yinlin.foundation.cryptography.IncrementalCipher
import love.yinlin.foundation.cryptography.RC4
import love.yinlin.foundation.cryptography.XChaCha20

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class CipherBenchmark {
    @Param("AES", "RC4", "XChaCha20")
    var cipherName: String = "AES"

    @Param("64", "65536")
    var size: Int = 65536

    companion {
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
        data = SENTENCE.repeat(size / SENTENCE.length + 1).substring(0, size).convert()
        encrypted = cipher.encode(data)
        check(cipher.decode(encrypted).contentEquals(data))
    }

    @Benchmark
    open fun encode(): ByteArray = cipher.encode(data)

    @Benchmark
    open fun decode(): ByteArray = cipher.decode(encrypted)

    @Benchmark
    open fun incrementalEncode(): ByteArray {
        val output = Buffer()
        (cipher as IncrementalCipher).newEncryptor(output).use {
            for (offset in data.indices step 8192) it.update(data, offset, minOf(offset + 8192, data.size))
            it.finish()
        }
        return output.readByteArray()
    }

    @Benchmark
    open fun incrementalDecode(): ByteArray = incrementalDecode(8192)

    @Benchmark
    open fun incrementalDecodeSmallChunks(): ByteArray = incrementalDecode(7)

    private fun incrementalDecode(chunkSize: Int): ByteArray {
        val output = Buffer()
        (cipher as IncrementalCipher).newDecryptor(output).use {
            for (offset in encrypted.indices step chunkSize) it.update(encrypted, offset, minOf(offset + chunkSize, encrypted.size))
            it.finish()
        }
        return output.readByteArray()
    }
}
