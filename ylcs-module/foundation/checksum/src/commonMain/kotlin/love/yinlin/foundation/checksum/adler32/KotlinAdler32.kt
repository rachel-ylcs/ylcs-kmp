package love.yinlin.foundation.checksum.adler32

import love.yinlin.foundation.checksum.Checksum

class KotlinAdler32 : Checksum<Int>() {
    companion {
        private const val MODULUS: Int = 65521
        private const val BLOCK_SIZE: Int = 5552
    }

    private var a: Int = 1
    private var b: Int = 0

    override val value: Int get() = (b shl 16) or a

    fun update(v: Byte): KotlinAdler32 {
        a += v.toUByte().toInt()
        if (a >= MODULUS) a -= MODULUS
        b += a
        if (b >= MODULUS) b -= MODULUS
        return this
    }

    fun update(v1: Byte, v2: Byte): KotlinAdler32 {
        a += v1.toUByte().toInt()
        if (a >= MODULUS) a -= MODULUS
        b += a
        if (b >= MODULUS) b -= MODULUS
        a += v2.toUByte().toInt()
        if (a >= MODULUS) a -= MODULUS
        b += a
        if (b >= MODULUS) b -= MODULUS
        return this
    }

    fun update(v1: Byte, v2: Byte, v3: Byte): KotlinAdler32 {
        a += v1.toUByte().toInt()
        if (a >= MODULUS) a -= MODULUS
        b += a
        if (b >= MODULUS) b -= MODULUS
        a += v2.toUByte().toInt()
        if (a >= MODULUS) a -= MODULUS
        b += a
        if (b >= MODULUS) b -= MODULUS
        a += v3.toUByte().toInt()
        if (a >= MODULUS) a -= MODULUS
        b += a
        if (b >= MODULUS) b -= MODULUS
        return this
    }

    fun update(vararg arr: Byte): KotlinAdler32 {
        for (v in arr) {
            a += v.toUByte().toInt()
            if (a >= MODULUS) a -= MODULUS
            b += a
            if (b >= MODULUS) b -= MODULUS
        }
        return this
    }

    override fun update(data: ByteArray, start: Int, end: Int): KotlinAdler32 {
        if (start !in 0 .. end || end > data.size) throw IndexOutOfBoundsException("Invalid range [$start, $end) for array of size ${data.size}")

        var sumA = a
        var sumB = b
        var position = start

        while (position < end) {
            val blockEnd = position + minOf(end - position, BLOCK_SIZE)
            while (position < blockEnd) {
                sumA += data[position++].toUByte().toInt()
                sumB += sumA
            }

            sumA %= MODULUS

            sumB = (sumB.toUInt() % MODULUS.toUInt()).toInt()
        }

        a = sumA
        b = sumB

        return this
    }

    override fun reset(): Int {
        val result = (b shl 16) or a
        a = 1
        b = 0
        return result
    }
}
