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
    private val words: LongArray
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
        words = LongArray(bitSize ushr 6)
    }

    /** Returns true when at least one bit changed. */
    fun add(key: Long): Boolean {
        var changed = false
        forEachProbe(key) { index ->
            val word = index ushr 6
            val previous = words[word]
            val updated = previous or (1L shl (index and 63))
            words[word] = updated
            changed = changed or (previous != updated)
        }
        return changed
    }

    fun mightContain(key: Long): Boolean {
        forEachProbe(key) { index ->
            if ((words[index ushr 6] and (1L shl (index and 63))) == 0L) return false
        }
        return true
    }

    fun clear() {
        words.fill(0L)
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
