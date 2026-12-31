package love.yinlin.foundation.digest.sm3

import love.yinlin.foundation.digest.BlockDigestSession
import love.yinlin.foundation.digest.ByteDigest
import love.yinlin.foundation.digest.IncrementalDigest
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian
import love.yinlin.io.IncrementalSession

class SM3 : ByteDigest(), IncrementalDigest<ByteArray, ByteArray> {
    companion {
        private val ROT: IntArray = IntArray(64) { i ->
            (if (i < 16) 0x79CC4519 else 0x7A879D8A).rotateLeft(i)
        }
    }

    private class Session : BlockDigestSession(Endian.BIG) {
        private val w = IntArray(68)

        private var h0 = 0x7380166F
        private var h1 = 0x4914B2B9
        private var h2 = 0x172442D7
        private var h3 = 0xDA8A0600.toInt()
        private var h4 = 0xA96F30BC.toInt()
        private var h5 = 0x163138AA
        private var h6 = 0xE38DEE4D.toInt()
        private var h7 = 0xB0FB0E4E.toInt()

        private fun expandAndCompress() {
            val w = w
            var j = 16
            while (j < 68) {
                val x = w[j - 16] xor w[j - 9] xor w[j - 3].rotateLeft(15)
                w[j] = x xor x.rotateLeft(15) xor x.rotateLeft(23) xor w[j - 13].rotateLeft(7) xor w[j - 6]
                j++
            }

            var a = h0
            var b = h1
            var c = h2
            var d = h3
            var e = h4
            var f = h5
            var g = h6
            var h = h7

            j = 0
            while (j < 16) {
                val a12 = a.rotateLeft(12)
                val ss1 = (a12 + e + ROT[j]).rotateLeft(7)
                val ss2 = ss1 xor a12
                val tt1 = (a xor b xor c) + d + ss2 + (w[j] xor w[j + 4])
                val tt2 = (e xor f xor g) + h + ss1 + w[j]
                d = c
                c = b.rotateLeft(9)
                b = a
                a = tt1
                h = g
                g = f.rotateLeft(19)
                f = e
                e = tt2 xor tt2.rotateLeft(9) xor tt2.rotateLeft(17)
                j++
            }

            while (j < 64) {
                val a12 = a.rotateLeft(12)
                val ss1 = (a12 + e + ROT[j]).rotateLeft(7)
                val ss2 = ss1 xor a12
                val ff = (a and b) or (c and (a xor b))
                val gg = g xor (e and (f xor g))
                val tt1 = ff + d + ss2 + (w[j] xor w[j + 4])
                val tt2 = gg + h + ss1 + w[j]

                d = c
                c = b.rotateLeft(9)
                b = a
                a = tt1

                h = g
                g = f.rotateLeft(19)
                f = e
                e = tt2 xor tt2.rotateLeft(9) xor tt2.rotateLeft(17)

                j++
            }

            h0 = h0 xor a
            h1 = h1 xor b
            h2 = h2 xor c
            h3 = h3 xor d

            h4 = h4 xor e
            h5 = h5 xor f
            h6 = h6 xor g
            h7 = h7 xor h
        }

        override fun compress(data: ByteArray, offset: Int) {
            val inputIO = ByteArrayIO(data)
            for (i in 0 ..< 16) {
                w[i] = inputIO.readInt(offset + i * 4, Endian.BIG)
            }
            expandAndCompress()
        }

        override fun digestBytes(): ByteArray = ByteArrayIO(32).write {
            writeInt(0, h0, Endian.BIG)
            writeInt(4, h1, Endian.BIG)
            writeInt(8, h2, Endian.BIG)
            writeInt(12, h3, Endian.BIG)
            writeInt(16, h4, Endian.BIG)
            writeInt(20, h5, Endian.BIG)
            writeInt(24, h6, Endian.BIG)
            writeInt(28, h7, Endian.BIG)
        }

        override fun clear() {
            super.clear()
            w.fill(0)
            h0 = 0
            h1 = 0
            h2 = 0
            h3 = 0
            h4 = 0
            h5 = 0
            h6 = 0
            h7 = 0
        }
    }

    override fun newDigest(): IncrementalSession<ByteArray, ByteArray> = Session()

    override fun encode(data: ByteArray): ByteArray = newDigest().use {
        it.update(data, 0, data.size)
        it.finish()
    }
}
