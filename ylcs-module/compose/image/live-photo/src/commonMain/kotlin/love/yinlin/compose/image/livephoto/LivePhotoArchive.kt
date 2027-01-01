package love.yinlin.compose.image.livephoto

import kotlinx.io.readByteArray
import love.yinlin.foundation.archive.ArchiveEntry
import love.yinlin.foundation.archive.ByteArrayArchiveInput
import love.yinlin.foundation.archive.zip.Zip
import love.yinlin.compose.image.standard.Jpeg

class LivePhotoArchive(val photo: ByteArray, val video: ByteArray) {
    companion {
        internal fun read(bytes: ByteArray, maxBytes: Int, animated: Boolean): Pair<ByteArray, ByteArray?> = Zip().openReader(ByteArrayArchiveInput(bytes)).use { archive ->
            var photo = -1
            var video = -1

            for ([index, entry] in archive.entries.withIndex()) {
                if (entry.kind != ArchiveEntry.Kind.FILE || entry.path.startsWith("__MACOSX/")) continue

                val name = entry.path.substringAfterLast('/')
                if (name.startsWith('.')) continue

                when (name.substringAfterLast('.', "").lowercase()) {
                    "jpg", "jpeg", "heic", "heif", "avif" -> {
                        require(photo == -1) { "Live Photo archive contains multiple covers" }
                        photo = index
                    }
                    "mov", "mp4" -> {
                        require(video == -1) { "Live Photo archive contains multiple videos" }
                        video = index
                    }
                }
            }

            require(photo >= 0 && video >= 0) { "Live Photo archive must contain a cover and a video" }

            val photoSize = archive.entries[photo].size
            val videoSize = archive.entries[video].size
            require(photoSize in 1L .. maxBytes.toLong() && videoSize in 1L .. (maxBytes - photoSize)) { "Live Photo archive exceeds the source byte budget" }

            val cover = archive.openEntry(photo).use { it.readByteArray() }
            val heif = MotionBox.isHeifCover(cover)
            require(Jpeg.matches(cover) || heif) { "Invalid Live Photo archive cover" }

            val clip = if (animated || heif) archive.openEntry(video).use { it.readByteArray() } else null
            cover to clip
        }

        fun read(bytes: ByteArray, maxBytes: Int): LivePhotoArchive {
            val [photo, video] = read(bytes, maxBytes, animated = true)
            return LivePhotoArchive(photo, requireNotNull(video))
        }
    }
}
