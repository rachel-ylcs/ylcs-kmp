package love.yinlin.foundation.structure.bitset

/** A mutable set of non-negative integer indexes, packed into 64-bit words. */
class BitSet(initialCapacity: Int = 0) {
    private var words: LongArray
    private var usedWords = 0

    init {
        require(initialCapacity >= 0) { "initialCapacity must be non-negative" }
        words = LongArray((initialCapacity.toLong() + 63L).ushr(6).toInt())
    }

    val isEmpty: Boolean get() = usedWords == 0

    val cardinality: Long
        get() {
            var result = 0L
            for (index in 0 ..< usedWords) result += words[index].countOneBits()
            return result
        }

    operator fun contains(index: Int): Boolean {
        val word = wordIndex(index)
        return word < usedWords && (words[word] and bitMask(index)) != 0L
    }

    fun set(index: Int): Boolean {
        val word = wordIndex(index)
        val mask = bitMask(index)
        ensureCapacity(word + 1)
        val previous = words[word]
        words[word] = previous or mask
        if (word >= usedWords) usedWords = word + 1
        return (previous and mask) == 0L
    }

    fun clear(index: Int): Boolean {
        val word = wordIndex(index)
        if (word >= usedWords) return false
        val previous = words[word]
        val updated = previous and bitMask(index).inv()
        if (previous == updated) return false
        words[word] = updated
        if (word == usedWords - 1 && updated == 0L) trim()
        return true
    }

    fun clear() {
        words.fill(0L, toIndex = usedWords)
        usedWords = 0
    }

    /** Returns the next member at or after [fromIndex], or -1 if none exists. */
    fun nextSetBit(fromIndex: Int): Int {
        var word = wordIndex(fromIndex)
        if (word >= usedWords) return -1
        var bits = words[word] and (-1L shl (fromIndex and 63))
        while (bits == 0L) {
            word++
            if (word == usedWords) return -1
            bits = words[word]
        }
        return (word shl 6) + bits.countTrailingZeroBits()
    }

    fun intersects(other: BitSet): Boolean {
        for (index in 0 ..< minOf(usedWords, other.usedWords)) {
            if ((words[index] and other.words[index]) != 0L) return true
        }
        return false
    }

    fun and(other: BitSet) {
        val limit = minOf(usedWords, other.usedWords)
        for (index in 0 ..< limit) words[index] = words[index] and other.words[index]
        words.fill(0L, limit, usedWords)
        usedWords = limit
        trim()
    }

    fun or(other: BitSet) {
        val overlap = minOf(usedWords, other.usedWords)
        ensureCapacity(other.usedWords)
        for (index in 0 ..< overlap) words[index] = words[index] or other.words[index]
        if (other.usedWords > usedWords) {
            other.words.copyInto(words, usedWords, usedWords, other.usedWords)
            usedWords = other.usedWords
        }
    }

    fun xor(other: BitSet) {
        val overlap = minOf(usedWords, other.usedWords)
        ensureCapacity(other.usedWords)
        for (index in 0 ..< overlap) words[index] = words[index] xor other.words[index]
        if (other.usedWords > usedWords) {
            other.words.copyInto(words, usedWords, usedWords, other.usedWords)
            usedWords = other.usedWords
        }
        trim()
    }

    fun andNot(other: BitSet) {
        for (index in 0 ..< minOf(usedWords, other.usedWords)) {
            words[index] = words[index] and other.words[index].inv()
        }
        trim()
    }

    private fun trim() {
        while (usedWords > 0 && words[usedWords - 1] == 0L) usedWords--
    }

    private fun ensureCapacity(required: Int) {
        if (required > words.size) words = words.copyOf(maxOf(required, words.size * 2))
    }

    private fun wordIndex(index: Int): Int {
        require(index >= 0) { "index must be non-negative" }
        return index ushr 6
    }

    private fun bitMask(index: Int): Long = 1L shl (index and 63)
}
