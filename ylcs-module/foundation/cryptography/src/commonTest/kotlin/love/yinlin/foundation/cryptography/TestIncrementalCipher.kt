package love.yinlin.foundation.cryptography

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import love.yinlin.foundation.cryptography.aes.AES
import love.yinlin.foundation.cryptography.aes.KotlinAes
import love.yinlin.foundation.cryptography.rc4.RC4
import love.yinlin.foundation.cryptography.xchacha20.XChaCha20
import love.yinlin.io.IncrementalSession

class TestIncrementalCipher {
    private fun transform(session: IncrementalSession<ByteArray, Unit>, data: ByteArray, chunkSize: Int) {
        session.use {
            var start = 0
            while (start < data.size) {
                val end = minOf(start + chunkSize, data.size)
                it.update(data, start, end)
                start = end
            }
            it.finish()
        }
    }

    @Test
    fun deterministicCiphersMatchOneShotAcrossBlockBoundaries() {
        val key = ByteArray(16) { it.toByte() }
        val data = ByteArray(256) { (it * 19).toByte() }
        val ciphers: List<Cipher> = [AES(key), AES(key, padding = AES.Padding.NONE), RC4(key)]
        for (cipher in ciphers) {
            val incremental = cipher as IncrementalCipher
            val encrypted = Buffer()
            val decrypted = Buffer()
            transform(incremental.newEncryptor(encrypted), data, 17)
            val ciphertext = encrypted.readByteArray()
            assertContentEquals(cipher.encode(data), ciphertext)
            transform(incremental.newDecryptor(decrypted), ciphertext, 1)
            assertContentEquals(data, decrypted.readByteArray())
        }
    }

    @Test
    fun aesChecksTheFinalBlockAtFinish() {
        val cipher = AES(ByteArray(16))
        val data = ByteArray(16)
        val output = Buffer()
        cipher.newDecryptor(output).use {
            val ciphertext = cipher.encode(data)
            it.update(ciphertext, 0, ciphertext.size - 1)
            assertEquals(16L, output.size)
            assertFailsWith<IllegalArgumentException> { it.finish() }
            assertFailsWith<IllegalStateException> { it.update(ciphertext, 0, ciphertext.size) }
        }
        val malformed = AES(ByteArray(16), padding = AES.Padding.NONE).encode(ByteArray(16))
        cipher.newDecryptor(Buffer()).use {
            it.update(malformed, 0, malformed.size)
            assertFailsWith<IllegalArgumentException> { it.finish() }
        }
    }

    @Test
    fun aesMatchesExistingCiphertextWithIndependentBatchedSessions() {
        for (keySize in [16, 24, 32]) {
            val key = ByteArray(keySize) { (it * 3).toByte() }
            val reference = KotlinAes(key, AES.Padding.PKCS7)
            val cipher = AES(key)
            key.fill(0)
            for (size in [0, 1, 15, 16, 17, 8191, 8192, 8193, 16399]) {
                val plaintext = ByteArray(size) { (it * 19 + it / 31).toByte() }
                val ciphertext = reference.encode(plaintext)
                assertContentEquals(ciphertext, cipher.encode(plaintext))
                assertContentEquals(plaintext, cipher.decode(ciphertext))
                val output = Buffer()
                transform(cipher.newEncryptor(output), plaintext, 8201)
                assertContentEquals(ciphertext, output.readByteArray())
                transform(cipher.newDecryptor(output), ciphertext, 8191)
                assertContentEquals(plaintext, output.readByteArray())
            }
        }
    }

    @Test
    fun xChaCha20PreservesNoncePrefixAndIndependentOffsets() {
        val cipher = XChaCha20(ByteArray(32) { it.toByte() })
        val data = ByteArray(20000) { (it * 17).toByte() }
        val other = data.copyOf(129)
        val first = Buffer()
        val second = Buffer()
        cipher.newEncryptor(first).use { a ->
            cipher.newEncryptor(second).use { b ->
                a.update(data, 0, 63)
                b.update(other, 0, other.size)
                a.update(data, 63, data.size)
                b.finish()
                a.finish()
            }
        }
        assertContentEquals(data, cipher.decode(first.readByteArray()))
        assertContentEquals(other, cipher.decode(second.readByteArray()))
        val decoded = Buffer()
        transform(cipher.newDecryptor(decoded), cipher.encode(data), 7)
        assertContentEquals(data, decoded.readByteArray())
        cipher.newDecryptor(Buffer()).use {
            it.update(ByteArray(23), 0, 23)
            assertFailsWith<IllegalArgumentException> { it.finish() }
        }
        val empty = Buffer()
        cipher.newEncryptor(empty).use { it.finish() }
        assertEquals(24L, empty.size)
    }
}
