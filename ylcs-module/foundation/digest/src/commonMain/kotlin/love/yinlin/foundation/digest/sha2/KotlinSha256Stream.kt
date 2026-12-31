package love.yinlin.foundation.digest.sha2

import love.yinlin.foundation.digest.DigestSession
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

internal class KotlinSha256Stream(private val type: SHA2.BitType) : DigestSession<ByteArray, ByteArray>() {
    companion {
        private val K256: IntArray = [
            0x428a2f98u.toInt(), 0x71374491u.toInt(), 0xb5c0fbcfu.toInt(), 0xe9b5dba5u.toInt(),
            0x3956c25bu.toInt(), 0x59f111f1u.toInt(), 0x923f82a4u.toInt(), 0xab1c5ed5u.toInt(),
            0xd807aa98u.toInt(), 0x12835b01u.toInt(), 0x243185beu.toInt(), 0x550c7dc3u.toInt(),
            0x72be5d74u.toInt(), 0x80deb1feu.toInt(), 0x9bdc06a7u.toInt(), 0xc19bf174u.toInt(),
            0xe49b69c1u.toInt(), 0xefbe4786u.toInt(), 0x0fc19dc6u.toInt(), 0x240ca1ccu.toInt(),
            0x2de92c6fu.toInt(), 0x4a7484aau.toInt(), 0x5cb0a9dcu.toInt(), 0x76f988dau.toInt(),
            0x983e5152u.toInt(), 0xa831c66du.toInt(), 0xb00327c8u.toInt(), 0xbf597fc7u.toInt(),
            0xc6e00bf3u.toInt(), 0xd5a79147u.toInt(), 0x06ca6351u.toInt(), 0x14292967u.toInt(),
            0x27b70a85u.toInt(), 0x2e1b2138u.toInt(), 0x4d2c6dfcu.toInt(), 0x53380d13u.toInt(),
            0x650a7354u.toInt(), 0x766a0abbu.toInt(), 0x81c2c92eu.toInt(), 0x92722c85u.toInt(),
            0xa2bfe8a1u.toInt(), 0xa81a664bu.toInt(), 0xc24b8b70u.toInt(), 0xc76c51a3u.toInt(),
            0xd192e819u.toInt(), 0xd6990624u.toInt(), 0xf40e3585u.toInt(), 0x106aa070u.toInt(),
            0x19a4c116u.toInt(), 0x1e376c08u.toInt(), 0x2748774cu.toInt(), 0x34b0bcb5u.toInt(),
            0x391c0cb3u.toInt(), 0x4ed8aa4au.toInt(), 0x5b9cca4fu.toInt(), 0x682e6ff3u.toInt(),
            0x748f82eeu.toInt(), 0x78a5636fu.toInt(), 0x84c87814u.toInt(), 0x8cc70208u.toInt(),
            0x90befffau.toInt(), 0xa4506cebu.toInt(), 0xbef9a3f7u.toInt(), 0xc67178f2u.toInt(),
        ]

        private val Initial224: IntArray = [
            0xc1059ed8u.toInt(),
            0x367cd507u.toInt(),
            0x3070dd17u.toInt(),
            0xf70e5939u.toInt(),
            0xffc00b31u.toInt(),
            0x68581511u.toInt(),
            0x64f98fa7u.toInt(),
            0xbefa4fa4u.toInt(),
        ]

        private val Initial256: IntArray = [
            0x6a09e667u.toInt(),
            0xbb67ae85u.toInt(),
            0x3c6ef372u.toInt(),
            0xa54ff53au.toInt(),
            0x510e527fu.toInt(),
            0x9b05688cu.toInt(),
            0x1f83d9abu.toInt(),
            0x5be0cd19u.toInt(),
        ]
    }

    private val state = IntArray(8)
    private val buffer = ByteArray(64)
    private val words = IntArray(64)
    private var buffered = 0
    private var totalBytes = 0uL

    init {
        require(type == SHA2.BitType.B224 || type == SHA2.BitType.B256)
        clear()
    }

    override fun sizeOf(data: ByteArray): Int = data.size

    override fun absorb(data: ByteArray, start: Int, end: Int) {
        totalBytes += (end - start).toULong()

        var cursor = start

        while (cursor < end) {
            if (buffered == 0 && end - cursor >= buffer.size) {
                compress(data, cursor)
                cursor += buffer.size
                continue
            }
            val count = minOf(buffer.size - buffered, end - cursor)
            data.copyInto(buffer, buffered, cursor, cursor + count)
            buffered += count
            cursor += count

            if (buffered == buffer.size) {
                compress(buffer)
                buffered = 0
            }
        }
    }

    override fun result(): ByteArray {
        buffer[buffered++] = 0x80.toByte()

        if (buffered > 56) {
            buffer.fill(0, buffered, 64)
            compress(buffer)
            buffered = 0
        }

        buffer.fill(0, buffered, 56)
        ByteArrayIO(buffer).writeULong(56, totalBytes shl 3, Endian.BIG)
        compress(buffer)

        return ByteArrayIO(type.bits / 8).write {
            for (i in 0 ..< type.bits / 32) {
                writeInt(i * 4, state[i], Endian.BIG)
            }
        }
    }

    private fun compress(block: ByteArray, offset: Int = 0) {
        val words = IntArray(64)

        val blockIO = ByteArrayIO(block)
        for (i in 0 ..< 16) words[i] = blockIO.readInt(offset + i * 4, Endian.BIG)

        for (i in 16 ..< 64) {
            val x = words[i - 15]
            val y = words[i - 2]

            val sigma0 = x.rotateRight(7) xor x.rotateRight(18) xor (x ushr 3)
            val sigma1 = y.rotateRight(17) xor y.rotateRight(19) xor (y ushr 10)
            words[i] = words[i - 16] + sigma0 + words[i - 7] + sigma1
        }

        var a = state[0]
        var b = state[1]
        var c = state[2]
        var d = state[3]
        var e = state[4]
        var f = state[5]
        var g = state[6]
        var h = state[7]

        for (i in 0 ..< 64) {
            val sigma1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
            val choice = (e and f) xor (e.inv() and g)
            val temp1 = h + sigma1 + choice + K256[i] + words[i]
            val sigma0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
            val majority = (a and b) xor (a and c) xor (b and c)
            val temp2 = sigma0 + majority

            h = g
            g = f
            f = e
            e = d + temp1
            d = c
            c = b
            b = a
            a = temp1 + temp2
        }

        state[0] += a
        state[1] += b
        state[2] += c
        state[3] += d
        state[4] += e
        state[5] += f
        state[6] += g
        state[7] += h
    }

    override fun clear() {
        when (type) {
            SHA2.BitType.B224 -> Initial224
            SHA2.BitType.B256 -> Initial256
            else -> error("Invalid SHA-2 type")
        }.copyInto(state)

        buffer.fill(0)
        words.fill(0)
        buffered = 0
        totalBytes = 0uL
    }
}
