package love.yinlin.compose.image.livephoto

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ImageProbe
import love.yinlin.io.ByteArrayIO

@Stable
internal data class MotionBox(val payload: Int, val end: Int) {
    companion {
        internal fun isStillBrand(brand: Int): Boolean = when (brand) {
            0x68656963, 0x68656978, 0x6d696631, 0x6d736631, // heic, heix, mif1, msf1
            0x68657663, 0x68657678, 0x61766966, 0x61766973 -> true // hevc, hevx, avif, avis
            else -> false
        }

        internal fun read(input: ByteArrayIO, start: Int, limit: Int): MotionBox? {
            if (start > limit - 8) return null

            val short = input.readUInt(start).toLong()
            val header = if (short == 1L) 16 else 8

            val size = when (short) {
                0L -> (limit - start).toLong()
                1L -> if (start <= limit - 16) input.readLong(start + 8) else return null
                else -> short
            }

            if (size !in header.toLong() .. (limit - start).toLong()) return null

            return MotionBox(start + header, start + size.toInt())
        }

        internal fun isHeifCover(bytes: ByteArray): Boolean {
            if (bytes.size < 16 || !ImageProbe.matchSignature(bytes, 4, "ftyp")) return false

            val input = ByteArrayIO(bytes)
            (val payload, val end) = read(input, 0, bytes.size) ?: return false

            if (end - payload < 8) return false

            if (isStillBrand(input.readInt(payload))) return true

            for (offset in payload + 8 ..< minOf(end - 3, 128) step 4) {
                if (isStillBrand(input.readInt(offset))) return true
            }

            return false
        }
    }
}
