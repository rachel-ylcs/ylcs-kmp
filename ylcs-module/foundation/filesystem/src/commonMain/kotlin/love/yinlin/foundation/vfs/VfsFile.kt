package love.yinlin.foundation.vfs

import kotlinx.io.IOException
import kotlinx.io.RawSink
import kotlinx.io.RawSource
import kotlinx.io.files.FileMetadata
import love.yinlin.foundation.fs.File

/**
 * 虚拟文件系统中的文件，实现现有 [File] 抽象类。
 */
class VfsFile internal constructor(
    val fileSystem: VirtualFileSystem,
    internal val location: VfsPath,
    override val isAbsolute: Boolean,
) : File() {
    override val name: String get() = location.name

    override val parent: File? get() = location.parent?.let { VfsFile(fileSystem, it, true) }

    override fun toString(): String = location.value

    override fun equals(other: Any?): Boolean = other is VfsFile && other.fileSystem === fileSystem && other.location == location

    override fun hashCode(): Int = 31 * fileSystem.hashCode() + location.hashCode()

    override suspend fun metadata(): FileMetadata? = metadataSync()

    override fun metadataSync(): FileMetadata? = fileSystem.metadata(location)

    override suspend fun delete() = deleteSync()

    override fun deleteSync() = fileSystem.delete(location)

    override suspend fun mkdir() = mkdirSync()

    override fun mkdirSync() = fileSystem.mkdir(location)

    override suspend fun move(dst: File) = moveSync(dst)

    override fun moveSync(dst: File) {
        val destination = when (dst) {
            is VfsFile -> {
                if (dst.fileSystem !== fileSystem) throw IOException("Cannot move between different virtual file systems: $dst")
                dst.location
            }
            else -> VfsPath.parse(dst.path, fileSystem.workingDirectory)
        }
        fileSystem.move(location, destination)
    }

    override suspend fun rawSource(): RawSource = rawSourceSync()

    override fun rawSourceSync(): RawSource = fileSystem.source(location)

    override suspend fun rawSink(append: Boolean): RawSink = rawSinkSync(append)

    override fun rawSinkSync(append: Boolean): RawSink = fileSystem.sink(location, append)

    override suspend fun list(): List<File> = listSync()

    override fun listSync(): List<File> = fileSystem.list(location).map { VfsFile(fileSystem, location / it, true) }

    override fun createSibling(filename: String): File = VfsFile(fileSystem, (location.parent ?: VfsPath.Root) / filename, true)
}
