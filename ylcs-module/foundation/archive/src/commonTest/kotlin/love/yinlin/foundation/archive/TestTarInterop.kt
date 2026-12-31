package love.yinlin.foundation.archive

import kotlinx.io.readByteArray
import love.yinlin.foundation.archive.tar.Tar
import love.yinlin.foundation.compression.gzip.Gzip
import kotlin.io.encoding.Base64
import kotlin.test.*
import kotlin.time.Instant

class TestTarInterop {
    @Test
    fun readsIndependentPaxFixtureAndRejectsHeaderCorruption() {
        // 由 Python tarfile 的 PAX 模式生成，gzip 仅用于缩小测试样本。
        val fixture = Gzip().decompress(Base64.decode("H4sIAAAAAAAC/+3W3QqCMBwF8F37FHuCua+0G6HLLnuFP22QkB/YAn37tIiIkG5SJM/vYhveDCZnZyIW8e5A7d6T8w2bhHwYm6XU+rUeviupZcp4y2ZwvQRq+u3ZOqktL0Je+ExpY4XSm4jBijgKJEIbptxjCHVi7Xj+Vfpca3O/C1KrE8Yl8j+5vHS+9v1QBj4cBKyLWED/G5l89L+y6P95+l/ymsIpc3njj6FqupgWLsKb5Yf9P8Nv/97/5r3/jeqvAPT/HGpq+/x354ocwgAAAAAAAAAAAAAAAPAHbgNTo6oAKAAA"))
        Tar().openReader(ByteArrayArchiveInput(fixture)).use {
            assertEquals(listOf("data.txt", "directory/" + "a".repeat(160)), it.entries.map(ArchiveEntry::path))
            assertEquals(Instant.fromEpochSeconds(1234, 125_000_000), it.entries[0].modifiedAt)
            assertContentEquals("pax payload".encodeToByteArray(), it.openEntry(1).use { item -> item.readByteArray() })
        }
        fixture[0] = 0
        assertFailsWith<ArchiveException> { Tar().openReader(ByteArrayArchiveInput(fixture)) }
    }
}
