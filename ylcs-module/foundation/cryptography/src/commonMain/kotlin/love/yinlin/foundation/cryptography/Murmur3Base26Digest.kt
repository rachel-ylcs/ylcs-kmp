package love.yinlin.foundation.cryptography

import love.yinlin.io.IncrementalSession

/**
 * 基于 MurmurHash3 64 位 fmix64 终结混合、xxHash64 风格轮结构与 SplitMix64 常量的自定义字符串摘要。
 *
 * 输入为 String 的 Char 序列，输出固定 32 位小写 Base26 字符串；不是标准 MurmurHash3 或 xxHash64。
 */
object Murmur3Base26Digest : StringDigest(), IncrementalDigest<String, String> {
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

    private class Session : DigestSession<String, String>() {
        private val states = SEEDS.copyOf()

        override fun sizeOf(data: String): Int = data.length

        override fun absorb(data: String, start: Int, end: Int) {
            for (index in states.indices) {
                var h = states[index]
                for (position in start ..< end) {
                    h = h xor (data[position].code.toLong() * MASKS[index])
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

    override fun newDigest(): IncrementalSession<String, String> = Session()

    override fun encode(data: String): String = digestOnce(data, data.length)
}
