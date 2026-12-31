package love.yinlin.foundation.digest.rachel

import love.yinlin.foundation.digest.DigestSession
import love.yinlin.foundation.digest.IncrementalDigest
import love.yinlin.foundation.digest.StringDigest
import love.yinlin.io.IncrementalSession

object RachelDigest : StringDigest(), IncrementalDigest<ByteArray, String> {
    private const val ALPHABET = "abcdefghijklmnopqrstuvwxyz"

    private val SEEDS: LongArray = [
        0x395b586ca42e1612UL.toLong(),
        0x1234567890ABCDEFUL.toLong(),
        0x9876543210FEDCBAuL.toLong()
    ]

    private val MASKS: LongArray = [
        0xbf58476d1ce4e5b9UL.toLong(),
        0x94d049bb133111ebUL.toLong(),
        0xff51afd7ed558ccdUL.toLong()
    ]

    private val LENGTHS: IntArray = [11, 11, 10] // 11 + 11 + 10 = 32

    private class Session : DigestSession<ByteArray, String>() {
        private val states = SEEDS.copyOf()

        override fun sizeOf(data: ByteArray): Int = data.size

        override fun absorb(data: ByteArray, start: Int, end: Int) {
            for (index in states.indices) {
                var h = states[index]
                for (position in start ..< end) {
                    h = h xor (data[position].toUByte().toLong() * MASKS[index])
                    h = h.rotateLeft(31)
                    h *= 0xbf58476d1ce4e5b9uL.toLong()
                }
                states[index] = h
            }
        }

        override fun result(): String = buildString(32) {
            for (index in states.indices) {
                var h = states[index]
                h = h xor (h ushr 33)
                h *= -0xae502812aa7333L
                h = h xor (h ushr 33)
                h *= -0x3b3146010f6d7dL
                h = h xor (h ushr 33)
                var n = if (h < 0) -(h + 1) else h
                repeat(LENGTHS[index]) {
                    append(ALPHABET[n.mod(26L).toInt()])
                    n /= 26
                    if (n == 0L) n = h xor 0x5555555555555555L
                }
            }
        }

        override fun clear() = states.fill(0)
    }

    override fun newDigest(): IncrementalSession<ByteArray, String> = Session()

    override fun encode(data: ByteArray): String = newDigest().use {
        it.update(data, 0, data.size)
        it.finish()
    }
}
