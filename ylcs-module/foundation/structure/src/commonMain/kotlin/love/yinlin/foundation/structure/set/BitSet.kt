package love.yinlin.foundation.structure.set

@Suppress("NOTHING_TO_INLINE")
class BitSet(initialCapacity: Int = 0) {
    companion {
        private inline fun bitMask(index: Int): Int = 1 shl (index and 31)

        private inline fun wordIndex(index: Int): Int {
            require(index >= 0) { "index must be non-negative" }
            return index ushr 5
        }
    }

    private var words: IntArray
    private var usedWords = 0

    init {
        require(initialCapacity >= 0) { "initialCapacity must be non-negative" }
        words = IntArray(((initialCapacity.toUInt() + 31u) shr 5).toInt())
    }

    val isEmpty: Boolean get() = usedWords == 0

    val cardinality: Long get() {
        var result = 0
        val storage = words
        for (index in 0 ..< usedWords) {
            result += storage[index].countOneBits()
        }
        return result.toUInt().toLong()
    }

    private fun trim() {
        while (usedWords > 0 && words[usedWords - 1] == 0) usedWords--
    }

    private fun ensureCapacity(required: Int) {
        if (required > words.size) words = words.copyOf(maxOf(required, words.size * 2))
    }

    operator fun contains(index: Int): Boolean {
        val word = wordIndex(index)
        return word < usedWords && (words[word] and bitMask(index)) != 0
    }

    fun set(index: Int): Boolean {
        val word = wordIndex(index)
        val mask = bitMask(index)

        if (word >= usedWords) {
            ensureCapacity(word + 1)
            words[word] = mask
            usedWords = word + 1
            return true
        }

        val storage = words
        val previous = storage[word]
        if ((previous and mask) != 0) return false

        storage[word] = previous or mask
        return true
    }

    fun clear(index: Int): Boolean {
        val word = wordIndex(index)
        if (word >= usedWords) return false

        val previous = words[word]
        val updated = previous and bitMask(index).inv()
        if (previous == updated) return false

        words[word] = updated
        if (word == usedWords - 1 && updated == 0) trim()

        return true
    }

    fun clear() {
        words.fill(0, toIndex = usedWords)
        usedWords = 0
    }

    /** Returns the next member at or after [fromIndex], or -1 if none exists. */
    fun nextSetBit(fromIndex: Int): Int {
        var word = wordIndex(fromIndex)
        if (word >= usedWords) return -1
        var bits = words[word] and (-1 shl (fromIndex and 31))

        while (bits == 0) {
            word++
            if (word == usedWords) return -1
            bits = words[word]
        }

        return (word shl 5) + bits.countTrailingZeroBits()
    }

    infix fun and(other: BitSet) {
        if (other === this) return

        val limit = minOf(usedWords, other.usedWords)
        val storage = words
        val source = other.words

        for (index in 0 ..< limit) {
            storage[index] = storage[index] and source[index]
        }

        if (limit < usedWords) storage.fill(0, limit, usedWords)
        usedWords = limit

        trim()
    }

    infix fun or(other: BitSet) {
        if (other === this) return

        val overlap = minOf(usedWords, other.usedWords)
        ensureCapacity(other.usedWords)

        for (index in 0 ..< overlap) {
            words[index] = words[index] or other.words[index]
        }

        if (other.usedWords > usedWords) {
            other.words.copyInto(words, usedWords, usedWords, other.usedWords)
            usedWords = other.usedWords
        }
    }

    infix fun xor(other: BitSet) {
        if (other === this) {
            clear()
            return
        }

        val overlap = minOf(usedWords, other.usedWords)
        ensureCapacity(other.usedWords)

        for (index in 0 ..< overlap) {
            words[index] = words[index] xor other.words[index]
        }

        if (other.usedWords > usedWords) {
            other.words.copyInto(words, usedWords, usedWords, other.usedWords)
            usedWords = other.usedWords
        }

        trim()
    }

    infix fun andNot(other: BitSet) {
        if (other === this) {
            clear()
            return
        }

        for (index in 0 ..< minOf(usedWords, other.usedWords)) {
            words[index] = words[index] and other.words[index].inv()
        }

        trim()
    }

    infix fun intersects(other: BitSet): Boolean {
        for (index in 0 ..< minOf(usedWords, other.usedWords)) {
            if ((words[index] and other.words[index]) != 0) return true
        }
        return false
    }
}
