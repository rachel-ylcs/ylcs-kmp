package love.yinlin.compose.image.livephoto

import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import love.yinlin.foundation.archive.ArchiveEntry
import love.yinlin.foundation.archive.zip.Zip
import love.yinlin.io.ByteArrayIO
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class EmbeddedMotionPhotoTest {
    @Test
    fun recognizesUnmarkedJpegAndVendorTrailersWithoutScanningMetadataAsVideo() {
        val jpeg = testJpeg()
        val video = testVideo()
        val samsung = jpeg + "MotionPhoto_Data".encodeToByteArray() + video + "SEFT".encodeToByteArray()
        val markerEnd = jpeg.size + 16
        assertEquals(EmbeddedMotionPhoto(markerEnd, markerEnd, markerEnd + video.size), findEmbeddedMotionPhoto(samsung))
        assertEquals(EmbeddedMotionPhoto(jpeg.size, jpeg.size, jpeg.size + video.size), findEmbeddedMotionPhoto(jpeg + video))
        assertEquals(EmbeddedMotionPhoto(jpeg.size, jpeg.size, jpeg.size + video.size), findEmbeddedMotionPhoto(jpeg + video + "LIVE_".encodeToByteArray()))
        assertNull(findEmbeddedMotionPhoto(jpeg))
        assertNull(findEmbeddedMotionPhoto(jpeg + video.copyOf(video.size - 1)))
        assertNull(findEmbeddedMotionPhoto(testJpeg(video) + "not video".encodeToByteArray()))
    }

    @Test
    fun readsHeifMotionVideoBoxAndRejectsAnAudioOnlyTrailer() {
        val photo = box("ftyp", "heic".encodeToByteArray() + ByteArray(4)) + box("meta", ByteArray(4))
        val video = testVideo()
        val bytes = photo + box("mpvd", video + box("sefd", ByteArray(5)))
        assertEquals(EmbeddedMotionPhoto(photo.size, photo.size + 8, photo.size + 8 + video.size), findEmbeddedMotionPhoto(bytes))
        assertNull(findEmbeddedMotionPhoto(testJpeg() + testVideo("soun")))
    }

    @Test
    fun honorsAnExplicitlyDisabledGoogleMotionPhoto() {
        val payload = ("http://ns.adobe.com/xap/1.0/\u0000" +
            """<rdf:Description xmlns:GCamera="http://ns.google.com/photos/1.0/camera/" GCamera:MotionPhoto="0"/>""").encodeToByteArray()
        assertNull(findEmbeddedMotionPhoto(testJpeg(payload) + testVideo()))
    }

    @Test
    fun acceptsOnePhotoAndVideoInZipAndEnforcesExpandedBudget() {
        val output = Buffer()
        val jpeg = testJpeg()
        val video = testVideo()
        Zip().openWriter(output).use { writer ->
            writer.writeEntry(ArchiveEntry("IMG.JPG", ArchiveEntry.Kind.FILE, jpeg.size.toLong()), Buffer().apply { write(jpeg) })
            writer.writeEntry(ArchiveEntry("IMG.MOV", ArchiveEntry.Kind.FILE, video.size.toLong()), Buffer().apply { write(video) })
            writer.finish()
        }
        val bytes = output.readByteArray()
        val pair = readLivePhotoArchive(bytes, jpeg.size + video.size)
        assertContentEquals(jpeg, pair.photo)
        assertContentEquals(video, pair.video)
        assertFailsWith<IllegalArgumentException> { readLivePhotoArchive(bytes, jpeg.size + video.size - 1) }
        val [still, skippedVideo] = readLivePhotoArchive(bytes, jpeg.size + video.size, animated = false)
        assertContentEquals(jpeg, still)
        assertNull(skippedVideo)
        assertFailsWith<IllegalArgumentException> { readLivePhotoArchive(bytes, jpeg.size + video.size - 1, animated = false) }
    }

    private fun testJpeg(app: ByteArray = ByteArray(0)): ByteArray =
        byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xe1.toByte()) +
            ByteArrayIO(2).write { writeShort(0, (app.size + 2).toShort()) } + app +
            byteArrayOf(0xff.toByte(), 0xda.toByte(), 0, 2, 0xff.toByte(), 0, 7, 0xff.toByte(), 0xd0.toByte(), 0xff.toByte(), 0xd9.toByte())

    private fun testVideo(handler: String = "vide"): ByteArray =
        box("ftyp", "isom".encodeToByteArray() + ByteArray(4)) +
            box("moov", box("trak", box("mdia", box("hdlr", ByteArray(8) + handler.encodeToByteArray())))) + box("mdat", byteArrayOf(1))

    private fun box(type: String, payload: ByteArray): ByteArray = ByteArrayIO(payload.size + 8).write {
        writeInt(0, size)
        writeByteArray(4, type.encodeToByteArray())
        writeByteArray(8, payload)
    }
}
