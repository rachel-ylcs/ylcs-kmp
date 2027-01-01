package love.yinlin.compose.image.livephoto

import love.yinlin.compose.image.core.ImageProbe
import love.yinlin.compose.image.standard.Jpeg
import love.yinlin.io.ByteArrayIO

@Suppress("HttpUrlsUsage")
data class EmbeddedMotionPhoto(val photoEnd: Int, val videoStart: Int, val videoEnd: Int) {
    companion {
        private const val JPEG_XMP_SIGNATURE = "http://ns.adobe.com/xap/1.0/\u0000"
        private val cameraNamespace = Regex("""xmlns:([\w.-]+)\s*=\s*["']http://ns\.google\.com/photos/1\.0/camera/["']""")
        private val motionPhotoAttribute = Regex("""(?:^|\s)([\w.-]+):MotionPhoto\s*=\s*["']([+-]?\d+)["']""")

        /** 只在 JPEG 结束标记之后定位视频，跳过扫描数据中的填充和 restart 标记 */
        private fun jpegImageEnd(input: ByteArrayIO): Int? {
            val bytes = input.bytes
            var offset = 2
            var scanning = false

            while (offset < bytes.size) {
                if (bytes[offset] != 0xff.toByte()) {
                    if (!scanning) return null
                    while (offset < bytes.size && bytes[offset] != 0xff.toByte()) offset++
                }

                while (offset < bytes.size && bytes[offset] == 0xff.toByte()) offset++

                if (offset >= bytes.size) return null

                when (val marker = input.readUByte(offset++).toInt()) {
                    0xd9 -> return offset
                    0x00, in 0xd0 .. 0xd7 -> if (!scanning) return null
                    0x01 -> Unit
                    else -> {
                        if (offset > bytes.size - 2) return null
                        val size = input.readUShort(offset).toInt()
                        if (size < 2 || size > bytes.size - offset) return null
                        if (marker == 0xe1 && isMotionDisabled(input, offset + 2, size - 2)) return null
                        offset += size
                        scanning = marker == 0xda
                    }
                }
            }

            return null
        }

        private fun isMotionDisabled(input: ByteArrayIO, start: Int, length: Int): Boolean {
            if (length <= JPEG_XMP_SIGNATURE.length || !ImageProbe.matchSignature(input.bytes, start, JPEG_XMP_SIGNATURE)) return false
            val xml = input.readString(start + JPEG_XMP_SIGNATURE.length, length - JPEG_XMP_SIGNATURE.length)
            val prefixes = cameraNamespace.findAll(xml).map { it.groupValues[1] }.toSet()
            return motionPhotoAttribute.findAll(xml).any { it.groupValues[1] in prefixes && it.groupValues[2].toLongOrNull() != 1L }
        }

        private fun findVideoTrailer(input: ByteArrayIO, start: Int, limit: Int, photoEnd: Int?): EmbeddedMotionPhoto? {
            var candidates = 0
            for (offset in start .. limit - 16) {
                if (input.bytes[offset + 4] != 'f'.code.toByte() || !ImageProbe.matchSignature(input.bytes, offset + 4, "ftyp")) continue
                if (++candidates > 64) return null
                val end = motionVideoEnd(input, offset, limit) ?: continue
                return EmbeddedMotionPhoto(photoEnd ?: offset, offset, end)
            }
            return null
        }

        /** 使用完整的 BMFF box 边界去掉厂商尾标，允许视频前后存在非视频数据 */
        private fun motionVideoEnd(input: ByteArrayIO, start: Int, limit: Int): Int? {
            if (start > limit - 16 || !ImageProbe.matchSignature(input.bytes, start + 4, "ftyp")) return null
            val ftyp = MotionBox.read(input, start, limit) ?: return null
            if (ftyp.end - ftyp.payload < 8 || ftyp.end - start > 1024 || MotionBox.isStillBrand(input.readInt(ftyp.payload))) return null
            var offset = ftyp.end
            var videoTrack = false
            var mediaData = false

            repeat(4096) {
                val box = MotionBox.read(input, offset, limit) ?: return if (videoTrack && mediaData) offset else null
                when (input.readInt(offset + 4)) {
                    0x6d6f6f76 -> videoTrack = hasVideoTrack(input, box) // moov
                    0x6d646174 -> mediaData = mediaData || box.end > box.payload // mdat
                    0x66747970, 0x73656664 -> return if (videoTrack && mediaData) offset else null // ftyp, sefd
                }
                offset = box.end
            }
            return null
        }

        private fun hasVideoTrack(input: ByteArrayIO, movie: MotionBox): Boolean {
            var position = movie.payload

            while (position <= movie.end - 8) {
                val child = MotionBox.read(input, position, movie.end) ?: return false
                if (ImageProbe.matchSignature(input.bytes, position + 4, "trak")) {
                    val media = findMotionChild(input, child, "mdia")
                    val handler = media?.let { findMotionChild(input, it, "hdlr") }
                    if (handler != null && handler.end - handler.payload >= 12 && ImageProbe.matchSignature(input.bytes, handler.payload + 8, "vide")) return true
                }
                position = child.end
            }

            return false
        }

        private fun findMotionChild(input: ByteArrayIO, parent: MotionBox, type: String): MotionBox? {
            var position = parent.payload

            while (position <= parent.end - 8) {
                val child = MotionBox.read(input, position, parent.end) ?: return null
                if (ImageProbe.matchSignature(input.bytes, position + 4, type)) return child
                position = child.end
            }

            return null
        }

        internal fun find(bytes: ByteArray): EmbeddedMotionPhoto? {
            if (Jpeg.matches(bytes)) {
                // 普通 JPEG 的结束标记通常位于文件尾，可直接走原来的解码路径
                if (bytes[bytes.lastIndex - 1] == 0xff.toByte() && bytes.last() == 0xd9.toByte()) return null
                val input = ByteArrayIO(bytes)
                val photoEnd = jpegImageEnd(input) ?: return null
                return findVideoTrailer(input, photoEnd, input.size, null)
            }

            if (!MotionBox.isHeifCover(bytes)) return null

            val input = ByteArrayIO(bytes)
            var offset = 0
            var hasImageMetadata = false

            while (offset <= input.size - 8) {
                val box = MotionBox.read(input, offset, input.size)
                if (box == null || (offset != 0 && ImageProbe.matchSignature(bytes, offset + 4, "ftyp"))) break
                if (ImageProbe.matchSignature(bytes, offset + 4, "meta")) hasImageMetadata = true
                if (hasImageMetadata && ImageProbe.matchSignature(bytes, offset + 4, "mpvd")) {
                    return findVideoTrailer(input, box.payload, box.end, offset)
                }
                offset = box.end
            }

            return if (hasImageMetadata) findVideoTrailer(input, offset, input.size, offset) else null
        }
    }
}
