package love.yinlin.compose.image.standard

import kotlinx.coroutines.test.runTest
import kotlinx.io.Buffer
import love.yinlin.compose.image.core.ByteArrayImageResult
import love.yinlin.compose.image.core.ImageFetchContext
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class StandardImageInputTest {
    @Test
    fun streamAcceptsExactlyTheByteBudget() = runTest {
        val bytes = ByteArray(16385) { it.toByte() }
        val input = StreamImageInput("exact") { Buffer().apply { write(bytes) } }
        val context = FetchContext(bytes.size)

        assertContentEquals(bytes, input.fetch(context).readByteArray())
        assertEquals(bytes.size.toLong(), context.received)
    }

    @Test
    fun streamRejectsBytesBeyondTheBudgetWithoutReportingThem() = runTest {
        val input = StreamImageInput("oversized") { Buffer().apply { write(ByteArray(16385)) } }
        val context = FetchContext(16384)

        assertFailsWith<IllegalArgumentException> { input.fetch(context) }
        assertTrue(context.received in 0L .. context.maxBytes.toLong())
    }

    @Test
    fun base64ChecksTheDecodedSizeAndSeparatesDifferentContents() = runTest {
        val input = Base64ImageInput("AQID")
        assertFailsWith<IllegalArgumentException> { input.fetch(FetchContext(2)) }
        assertContentEquals(byteArrayOf(1, 2, 3), input.fetch(FetchContext(3)).readByteArray())
        assertEquals(input.cacheKey, Base64ImageInput("AQID").cacheKey)
        assertNotEquals(input.cacheKey, Base64ImageInput("AQIE").cacheKey)
    }
}

private class FetchContext(override val maxBytes: Int) : ImageFetchContext {
    var received = 0L
        private set

    override fun progress(received: Long, total: Long?) {
        this.received = received
    }

    override suspend fun fetchHttp(url: String, headers: Map<String, String>): ByteArrayImageResult = error("Unexpected HTTP request")
}
