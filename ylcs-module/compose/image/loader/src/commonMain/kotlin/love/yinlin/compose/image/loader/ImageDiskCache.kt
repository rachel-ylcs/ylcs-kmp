package love.yinlin.compose.image.loader

import kotlinx.io.readByteArray
import love.yinlin.compose.cache.DiskPolicy
import love.yinlin.compose.cache.FileDiskStorage
import love.yinlin.exception.catchingDefault
import love.yinlin.foundation.fs.File
import love.yinlin.io.ByteArrayIO
import love.yinlin.compose.image.core.ImageContentKey

/** Encoded HTTP responses, using the existing image cache directory and record format. */
class ImageDiskCache(
    directory: File,
    maxBytes: Long,
    private val maxSourceBytes: Int
) {
    companion {
        private const val MAGIC = 0x19911211
    }

    private val storage = FileDiskStorage(File(directory, "rachel-image"), DiskPolicy.Lru(maxBytes))

    suspend fun read(key: String): ByteArray? {
        val fileKey = ImageContentKey.hash(key)
        return catchingDefault<ByteArray?>(default = { _ ->
            storage.remove(fileKey)
            null
        }) {
            storage.read(fileKey) { source ->
                val header = ByteArrayIO(source.readByteArray(8))
                require(header.readInt(0) == MAGIC)
                val dataSize = header.readInt(4)
                require(dataSize in 1 .. maxSourceBytes)
                val bytes = source.readByteArray(dataSize)
                require(source.exhausted())

                bytes
            }
        }

    }

    suspend fun write(key: String, bytes: ByteArray) {
        require(bytes.size in 1 .. maxSourceBytes)

        storage.write(ImageContentKey.hash(key)) { sink ->
            val header = ByteArrayIO(8).write {
                writeInt(0, MAGIC)
                writeInt(4, bytes.size)
            }
            sink.write(header)
            sink.write(bytes)
        }
    }

    suspend fun clear() = storage.clear()
}
