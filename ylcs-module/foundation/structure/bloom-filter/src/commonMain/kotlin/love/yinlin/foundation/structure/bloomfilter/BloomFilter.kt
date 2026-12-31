package love.yinlin.foundation.structure.bloomfilter

import kotlin.math.ceil
import kotlin.math.expm1
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * A probabilistic membership filter for 64-bit keys.
 *
 * A negative [mightContain] result is definitive. A positive result may be a false positive.
 * For other key types, supply a stable, well-distributed 64-bit hash as the key.
 * Exceeding [expectedInsertions] increases the false-positive rate. Instances are not thread-safe.
 */
class BloomFilter(val expectedInsertions: Int, val falsePositiveProbability: Double = 0.01) {
    private val words: IntArray
    private val mask: Int
    private val mixEachProbe: Boolean
    val hashCount: Int
    val bitSize: Int

    init {
        require(expectedInsertions > 0) { "expectedInsertions must be positive" }
        require(falsePositiveProbability > 0.0 && falsePositiveProbability < 1.0) {
            "falsePositiveProbability must be between zero and one"
        }

        val logProbability = ln(falsePositiveProbability)
        hashCount = (-logProbability / ln(2.0)).roundToInt().coerceAtLeast(1)
        // Solve for the required capacity after rounding the number of probes to an integer.
        val minimumBits = ceil(-expectedInsertions.toDouble() * hashCount / ln(-expm1(logProbability / hashCount)))
        require(minimumBits <= (1 shl 30)) { "requested filter is too large" }

        // A power-of-two capacity avoids division for every probe.
        bitSize = if (minimumBits <= 64.0) 64 else 1 shl (32 - (minimumBits.toInt() - 1).countLeadingZeroBits())
        mask = bitSize - 1
        // A pair of indexes offers too few distinct probe sequences for some small, precise filters.
        mixEachProbe = bitSize.toDouble() * bitSize * falsePositiveProbability < 128.0
        words = IntArray(bitSize ushr 5)
    }

    /** Returns true when at least one bit changed. */
    fun add(key: Long): Boolean {
        val words = words
        var changed = 0
        forEachProbe(key) { index ->
            val word = index ushr 5
            val bit = 1 shl (index and 31)
            val previous = words[word]
            val updated = previous or bit
            words[word] = updated
            changed = changed or (previous xor updated)
        }
        return changed != 0
    }

    fun mightContain(key: Long): Boolean {
        val words = words
        forEachProbe(key) { index ->
            if ((words[index ushr 5] and (1 shl (index and 31))) == 0) return false
        }
        return true
    }

    fun clear() {
        words.fill(0)
    }

    private inline fun forEachProbe(key: Long, action: (Int) -> Unit) {
        if (mixEachProbe) {
            var seed = key
            repeat(hashCount) {
                action(mix(seed).toInt() and mask)
                seed += -7046029254386353131L
            }
        }
        else {
            val hash = mix(key)
            var probe = hash.toInt()
            val step = (hash ushr 32).toInt() or 1
            repeat(hashCount) {
                action(probe and mask)
                probe += step
            }
        }
    }

    private fun mix(key: Long): Long {
        var hash = key
        hash = (hash xor (hash ushr 33)) * -49064778989728563L
        hash = (hash xor (hash ushr 33)) * -4265267296055464877L
        return hash xor (hash ushr 33)
    }
}
