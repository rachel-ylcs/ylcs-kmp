package love.yinlin.foundation.vfs

import kotlinx.io.IOException
import kotlinx.io.RawSink
import kotlinx.io.RawSource
import kotlinx.io.files.FileMetadata

/**
 * 只读存储包装，所有修改操作都会被拒绝。
 */
class ReadOnlyStorage(val delegate: VfsStorage) : VfsStorage {
    override val isReadOnly: Boolean get() = true

    override fun metadata(path: VfsPath): FileMetadata? = delegate.metadata(path)

    override fun list(path: VfsPath): List<String> = delegate.list(path)

    override fun source(path: VfsPath): RawSource = delegate.source(path)

    override fun sink(path: VfsPath, append: Boolean): RawSink = throw readOnly(path)

    override fun mkdir(path: VfsPath): Unit = throw readOnly(path)

    override fun delete(path: VfsPath): Unit = throw readOnly(path)

    override fun move(source: VfsPath, destination: VfsPath): Unit = throw readOnly(source)

    private fun readOnly(path: VfsPath): IOException = IOException("Read-only virtual file system: $path")
}
