package love.yinlin.foundation.vfs

import kotlinx.io.IOException
import kotlinx.io.RawSink
import kotlinx.io.RawSource
import kotlinx.io.buffered
import kotlinx.io.files.FileMetadata
import kotlinx.io.files.FileNotFoundException
import kotlinx.io.readByteArray

/**
 * 可写覆盖层。
 *
 * 读取优先命中 [upper]，未命中时回退到 [lower]；写入只落到 [upper]。
 * 删除下层条目时在当前覆盖层记录隐藏标记，使其和整个子树不再出现。
 * 在已删除的下层目录位置重新创建目录时使用不透明目录标记，避免旧的下层子项重新出现在目录列表中。
 */
class OverlayStorage(val lower: VfsStorage, val upper: VfsStorage = MemoryStorage()) : VfsStorage {
    private val tombstones: MutableSet<VfsPath> = mutableSetOf()
    private val opaqueDirectories: MutableSet<VfsPath> = mutableSetOf()

    override val isReadOnly: Boolean get() = upper.isReadOnly

    private fun hasTombstoneAncestor(path: VfsPath): Boolean {
        var current: VfsPath? = path
        while (current != null) {
            if (current in tombstones) return true
            current = current.parent
        }
        return false
    }

    private fun hasOpaqueAncestor(path: VfsPath): Boolean {
        var current = path.parent
        while (current != null) {
            if (current in opaqueDirectories) return true
            current = current.parent
        }
        return false
    }

    private fun hasUpperFileAncestor(path: VfsPath): Boolean {
        var current = path.parent
        while (current != null) {
            if (upper.metadata(current)?.isRegularFile == true) return true
            current = current.parent
        }
        return false
    }

    private fun lowerVisible(path: VfsPath): Boolean = !hasTombstoneAncestor(path) && !hasOpaqueAncestor(path) && !hasUpperFileAncestor(path)

    override fun metadata(path: VfsPath): FileMetadata? {
        if (hasTombstoneAncestor(path) || hasUpperFileAncestor(path)) return null
        val upperMetadata = upper.metadata(path)
        if (upperMetadata != null) return upperMetadata
        if (hasOpaqueAncestor(path)) return null
        return lower.metadata(path)
    }

    override fun list(path: VfsPath): List<String> {
        if (metadata(path)?.isDirectory != true) return []
        val names = mutableSetOf<String>()

        if (upper.metadata(path)?.isDirectory == true) names.addAll(upper.list(path))

        val lowerListingVisible = lowerVisible(path) && path !in opaqueDirectories
        if (lowerListingVisible && lower.metadata(path)?.isDirectory == true) names.addAll(lower.list(path))

        return names.filter { name -> metadata(path / name) != null }.sorted()
    }

    override fun source(path: VfsPath): RawSource {
        val metadata = metadata(path) ?: throw FileNotFoundException("No such file or directory: $path")
        if (!metadata.isRegularFile) throw IOException("Not a regular file: $path")

        val upperMetadata = upper.metadata(path)
        if (upperMetadata?.isRegularFile == true) return upper.source(path)
        return lower.source(path)
    }

    override fun sink(path: VfsPath, append: Boolean): RawSink {
        if (upper.isReadOnly) throw IOException("Read-only virtual file system: $path")
        val parent = path.parent ?: throw IOException("Cannot write to the root directory: $path")
        val parentMetadata = metadata(parent) ?: throw IOException("Parent directory not found: $path")
        if (!parentMetadata.isDirectory) throw IOException("Parent is not a directory: $path")

        val upperMetadata = upper.metadata(path)
        val lowerMetadata = if (lowerVisible(path)) lower.metadata(path) else null
        if (upperMetadata?.isDirectory == true || (upperMetadata == null && lowerMetadata?.isDirectory == true)) throw IOException("Is a directory: $path")

        ensureUpperDirectory(parent)
        if (append && upperMetadata?.isRegularFile != true && lowerMetadata?.isRegularFile == true) copyUp(path)

        tombstones.remove(path)
        opaqueDirectories.remove(path)
        return upper.sink(path, append)
    }

    override fun mkdir(path: VfsPath) {
        if (upper.isReadOnly) throw IOException("Read-only virtual file system: $path")
        if (path.isRoot) return

        var current = VfsPath.Root
        for (segment in path.segments) {
            current = current / segment
            val currentMetadata = metadata(current)
            if (currentMetadata?.isRegularFile == true) throw IOException("Not a directory: $current")
            if (currentMetadata?.isDirectory == true) continue

            ensureUpperDirectory(current.parent ?: continue)
            val lowerIsDirectory = lower.metadata(current)?.isDirectory == true
            val hiddenByOpaqueDirectory = hasOpaqueAncestor(current)
            tombstones.remove(current)
            opaqueDirectories.remove(current)
            upper.mkdir(current)
            if (lowerIsDirectory && !hiddenByOpaqueDirectory) opaqueDirectories.add(current)
        }
    }

    override fun delete(path: VfsPath) {
        if (upper.isReadOnly) throw IOException("Read-only virtual file system: $path")
        if (path.isRoot) throw IOException("Cannot delete the root directory")

        val metadata = metadata(path) ?: return
        if (metadata.isDirectory && list(path).isNotEmpty()) throw IOException("Directory not empty: $path")

        val upperMetadata = upper.metadata(path)
        if (upperMetadata != null) {
            if (upperMetadata.isDirectory && upper.list(path).isNotEmpty()) throw IOException("Directory not empty: $path")
            upper.delete(path)
        }

        val lowerMetadata = lower.metadata(path)
        pruneDescendantMarks(path)
        opaqueDirectories.remove(path)
        if (lowerMetadata != null) tombstones.add(path)
        else tombstones.remove(path)
    }

    override fun move(source: VfsPath, destination: VfsPath) {
        if (upper.isReadOnly) throw IOException("Read-only virtual file system: $source")
        if (source == destination) {
            if (metadata(source) != null) return
            throw FileNotFoundException("No such file or directory: $source")
        }
        if (source.isRoot || destination.isRoot) throw IOException("Cannot move the root directory")

        val sourceMetadata = metadata(source) ?: throw FileNotFoundException("No such file or directory: $source")
        val destinationParent = destination.parent ?: throw IOException("Destination parent directory not found: $destination")
        val parentMetadata = metadata(destinationParent) ?: throw IOException("Destination parent directory not found: $destination")
        if (!parentMetadata.isDirectory) throw IOException("Destination parent is not a directory: $destination")
        if (sourceMetadata.isDirectory && source.isAncestorOf(destination)) throw IOException("Cannot move a directory into itself: $source")

        val existing = metadata(destination)
        if (existing != null && (sourceMetadata.isDirectory || existing.isDirectory)) throw IOException("Cannot replace directory: $destination")

        copyEntry(source, destination)
        deleteTree(source)
    }

    private fun ensureUpperDirectory(directory: VfsPath) {
        if (directory.isRoot) return
        val metadata = upper.metadata(directory)
        if (metadata?.isDirectory == true) return
        if (metadata?.isRegularFile == true) throw IOException("Not a directory: $directory")
        ensureUpperDirectory(directory.parent!!)
        upper.mkdir(directory)
        opaqueDirectories.remove(directory)
    }

    private fun copyUp(path: VfsPath) {
        val bytes = readAll(path)
        upper.sink(path, false).buffered().use { it.write(bytes) }
    }

    private fun copyEntry(source: VfsPath, destination: VfsPath) {
        val metadata = metadata(source) ?: throw FileNotFoundException("No such file or directory: $source")
        if (metadata.isDirectory) {
            mkdir(destination)
            for (name in list(source)) copyEntry(source / name, destination / name)
        }
        else {
            val bytes = readAll(source)
            sink(destination, false).buffered().use { it.write(bytes) }
        }
    }

    private fun deleteTree(path: VfsPath) {
        val metadata = metadata(path) ?: return
        if (metadata.isDirectory) for (name in list(path)) deleteTree(path / name)
        delete(path)
    }

    private fun readAll(path: VfsPath): ByteArray = source(path).buffered().use { it.readByteArray() }

    private fun pruneDescendantMarks(path: VfsPath) {
        tombstones.removeAll { path.isAncestorOf(it) }
        opaqueDirectories.removeAll { path.isAncestorOf(it) }
    }
}
