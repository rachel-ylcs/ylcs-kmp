package love.yinlin.foundation.cryptography.aes

import kotlinx.io.Sink
import love.yinlin.exception.cleaning
import love.yinlin.foundation.cryptography.CipherSession
import love.yinlin.io.IncrementalSession

internal class PlatformAES(
    private val padding: AES.Padding,
    private val open: (encrypt: Boolean) -> AESBlocks,
) : AESBackend() {
    companion {
        private const val BLOCK = 16

        internal fun aesPaddingSize(lastBlock: ByteArray): Int {
            val padSize = lastBlock[BLOCK - 1].toUByte().toInt()
            var invalidPadding = if (padSize in 1 .. BLOCK) 0 else 1

            for (i in 0 ..< BLOCK) {
                val mask = (i - padSize) shr 31
                invalidPadding = invalidPadding or ((lastBlock[BLOCK - 1 - i].toUByte().toInt() xor padSize) and mask)
            }

            require(invalidPadding == 0) { "Invalid PKCS#7 padding" }
            return padSize
        }
    }

    override fun encode(data: ByteArray): ByteArray {
        val full = data.size - data.size % BLOCK

        if (padding == AES.Padding.NONE) {
            require(full == data.size) { "AES without padding requires complete blocks" }
            if (full == 0) return []
            return ByteArray(full).also { output -> open(true).use { it.transform(data, 0, full, output, 0) } }
        }

        require(data.size <= Int.MAX_VALUE - BLOCK) { "AES input is too large" }

        val output = ByteArray(full + BLOCK)
        val tail = ByteArray(BLOCK) { (BLOCK - data.size + full).toByte() }

        cleaning({
            data.copyInto(tail, 0, full)
            open(true).use {
                if (full != 0) it.transform(data, 0, full, output, 0)
                it.transform(tail, 0, BLOCK, output, full)
            }
        }) {
            tail.fill(0)
        }

        return output
    }

    override fun decode(data: ByteArray): ByteArray {
        require(data.size % BLOCK == 0) { "AES ciphertext must contain complete blocks" }

        val padded = padding == AES.Padding.PKCS7
        if (!padded && data.isEmpty()) return []

        require(data.isNotEmpty()) { "AES ciphertext with PKCS#7 padding cannot be empty" }

        return open(false).use {
            if (!padded) {
                ByteArray(data.size).also { output ->
                    it.transform(data, 0, data.size, output, 0)
                }
            }
            else {
                val tail = ByteArray(BLOCK)

                cleaning({
                    val last = data.size - BLOCK
                    it.transform(data, last, BLOCK, tail, 0)
                    val output = ByteArray(data.size - aesPaddingSize(tail))
                    if (last != 0) it.transform(data, 0, last, output, 0)
                    tail.copyInto(output, last, 0, output.size - last)
                }) {
                    tail.fill(0)
                }
            }
        }
    }

    override fun newEncryptor(output: Sink): IncrementalSession<ByteArray, Unit> = Session(output, true)

    override fun newDecryptor(output: Sink): IncrementalSession<ByteArray, Unit> = Session(output, false)

    private inner class Session(output: Sink, private val encrypt: Boolean) : CipherSession(output) {
        private val tail = ByteArray(BLOCK)
        private var outputBuffer = ByteArray(BLOCK)
        private val padded = padding == AES.Padding.PKCS7
        private val holdLast = padded && !encrypt
        private var buffered = 0
        private var blocks: AESBlocks? = null

        private fun transformBlocks(data: ByteArray, start: Int, count: Int) {
            val engine = blocks ?: open(encrypt).also { blocks = it }
            if (outputBuffer.size < count) {
                outputBuffer.fill(0)
                outputBuffer = ByteArray(maxOf(count, minOf(8192, outputBuffer.size * 2)))
            }
            engine.transform(data, start, count, outputBuffer, 0)
        }

        override fun transform(data: ByteArray, start: Int, end: Int) {
            var cursor = start

            if (buffered != 0) {
                val count = minOf(BLOCK - buffered, end - cursor)
                data.copyInto(tail, buffered, cursor, cursor + count)
                buffered += count
                cursor += count
                if (buffered != BLOCK || (holdLast && cursor == end)) return
                transformBlocks(tail, 0, BLOCK)
                output.write(outputBuffer, 0, BLOCK)
                buffered = 0
            }

            val available = end - cursor - if (holdLast) 1 else 0
            var whole = maxOf(0, available / BLOCK * BLOCK)

            while (whole > 0) {
                val count = minOf(whole, 8192)
                transformBlocks(data, cursor, count)
                output.write(outputBuffer, 0, count)
                cursor += count
                whole -= count
            }

            data.copyInto(tail, 0, cursor, end)
            buffered = end - cursor
        }

        override fun complete() {
            when {
                !padded -> require(buffered == 0) { "AES without padding requires complete blocks" }
                encrypt -> {
                    tail.fill((BLOCK - buffered).toByte(), buffered)
                    transformBlocks(tail, 0, BLOCK)
                    output.write(outputBuffer, 0, BLOCK)
                }
                else -> {
                    require(buffered == BLOCK) { "AES ciphertext must contain a final PKCS#7 block" }
                    transformBlocks(tail, 0, BLOCK)
                    output.write(outputBuffer, 0, BLOCK - aesPaddingSize(outputBuffer))
                }
            }
        }

        override fun clear() {
            tail.fill(0)
            outputBuffer.fill(0)
            blocks?.close()
            blocks = null
        }
    }
}
