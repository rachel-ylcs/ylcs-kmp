package love.yinlin.foundation.vfs

import kotlinx.io.IOException
import kotlinx.io.RawSink
import kotlinx.io.RawSource
import kotlinx.io.buffered
import kotlinx.io.files.FileMetadata
import kotlinx.io.files.FileNotFoundException
import kotlinx.io.readByteArray
import love.yinlin.foundation.fs.File

/**
 * 带挂载表以及工作目录的虚拟文件系统
 *
 * 所有路径都按 [VfsPath] 统一规范化；路由时优先匹配最长的挂载点
 *
 * 挂载点及其祖先目录作为虚拟目录始终存在，挂载点不能被删除或移动
 */
class VirtualFileSystem(private val root: VfsStorage = MemoryStorage()) : VfsStorage {
    private data class Location(val storage: VfsStorage, val path: VfsPath)

    private val mounts: MutableMap<VfsPath, VfsStorage> = mutableMapOf()

    /**
     * 当前工作目录，用于解析相对路径
     */
    var workingDirectory: VfsPath = VfsPath.Root
        private set

    val mountPoints: Set<VfsPath> get() = mounts.keys.toSet()

    override val isReadOnly: Boolean get() = root.isReadOnly && mounts.values.all { it.isReadOnly }

    private fun hasMountDescendant(path: VfsPath): Boolean = mounts.keys.any { path.isAncestorOf(it) }

    private fun isSyntheticDirectory(path: VfsPath): Boolean = path in mounts || hasMountDescendant(path)

    private fun locate(path: VfsPath): Location {
        var best: VfsPath? = null

        for (mount in mounts.keys) {
            if (path == mount || mount.isAncestorOf(path)) {
                if (best == null || mount.value.length > best.value.length) best = mount
            }
        }

        val matched = best ?: return Location(root, path)

        val storage = mounts.getValue(matched)
        return Location(storage, if (path == matched) VfsPath.Root else path.relativeTo(matched))
    }

    fun file(path: String): VfsFile {
        val absolute = path.startsWith('/') || path.startsWith('\\')
        return VfsFile(this, VfsPath.parse(path, workingDirectory), absolute)
    }

    fun file(parent: File, vararg parts: String): VfsFile {
        var current: VfsPath
        var absolute: Boolean

        if (parent is VfsFile && parent.fileSystem === this) {
            current = parent.location
            absolute = parent.isAbsolute
        }
        else {
            current = VfsPath.parse(parent.path, workingDirectory)
            absolute = parent.path.startsWith('/') || parent.path.startsWith('\\')
        }

        for (part in parts) {
            if (part.startsWith('/') || part.startsWith('\\')) absolute = true
            current = VfsPath.parse(part, current)
        }
        return VfsFile(this, current, absolute)
    }

    fun currentDirectoryFile(): File = VfsFile(this, workingDirectory, true)

    fun changeDirectory(path: VfsPath): Boolean {
        if (metadata(path)?.isDirectory != true) return false

        workingDirectory = path
        return true
    }

    internal fun resolve(file: File): VfsPath {
        if (file is VfsFile && file.fileSystem === this) return file.location
        return VfsPath.parse(file.path, workingDirectory)
    }

    fun setCurrentDirectory(file: File): Boolean = changeDirectory(resolve(file))

    fun mount(point: String, storage: VfsStorage, readOnly: Boolean = false) = mount(VfsPath.parse(point, workingDirectory), storage, readOnly)

    fun mount(point: VfsPath, storage: VfsStorage, readOnly: Boolean = false) {
        require(!point.isRoot) { "Cannot mount at the root directory" }

        require(point !in mounts) { "Mount point already exists: $point" }

        if (metadata(point)?.isRegularFile == true) throw IOException("Mount point is a regular file: $point")

        var ancestor = point.parent

        while (ancestor != null) {
            if (metadata(ancestor)?.isRegularFile == true) throw IOException("Mount ancestor is a regular file: $ancestor")
            ancestor = ancestor.parent
        }

        mounts[point] = if (readOnly && !storage.isReadOnly) ReadOnlyStorage(storage) else storage
    }

    fun unmount(point: String): VfsStorage? = unmount(VfsPath.parse(point, workingDirectory))

    fun unmount(point: VfsPath): VfsStorage? {
        val storage = mounts[point] ?: return null

        if (hasMountDescendant(point)) throw IOException("Cannot unmount a directory containing nested mount points: $point")

        mounts.remove(point)
        if (workingDirectory == point || point.isAncestorOf(workingDirectory)) workingDirectory = VfsPath.Root
        return storage
    }

    override fun metadata(path: VfsPath): FileMetadata? {
        if (isSyntheticDirectory(path)) return FileMetadata(isRegularFile = false, isDirectory = true, size = -1L)
        (val storage, val locatePath = path) = locate(path)
        return storage.metadata(locatePath)
    }

    override fun list(path: VfsPath): List<String> {
        val names: MutableSet<String> = []
        (val storage, val locatePath = path) = locate(path)
        names.addAll(storage.list(locatePath))
        for (mount in mounts.keys) {
            if (mount.parent == path) names.add(mount.name)
            else if (path.isAncestorOf(mount)) names.add(mount.segments[path.segments.size])
        }
        return names.sorted()
    }

    override fun source(path: VfsPath): RawSource {
        if (isSyntheticDirectory(path)) throw IOException("Is a directory: $path")
        (val storage, val locatePath = path) = locate(path)
        return storage.source(locatePath)
    }

    override fun sink(path: VfsPath, append: Boolean): RawSink {
        if (isSyntheticDirectory(path)) throw IOException("Is a directory: $path")

        (val storage, val locatePath = path) = locate(path)
        return storage.sink(locatePath, append)
    }

    override fun mkdir(path: VfsPath) {
        if (isSyntheticDirectory(path)) return

        (val storage, val locatePath = path) = locate(path)
        storage.mkdir(locatePath)
    }

    override fun delete(path: VfsPath) {
        if (path.isRoot) throw IOException("Cannot delete the root directory")

        if (path in mounts) throw IOException("Cannot delete a mount point: $path")

        if (hasMountDescendant(path)) throw IOException("Cannot delete a directory containing mount points: $path")

        (val storage, val locatePath = path) = locate(path)
        storage.delete(locatePath)
    }

    override fun move(source: VfsPath, destination: VfsPath) {
        if (source == destination) {
            if (metadata(source) == null) throw FileNotFoundException("No such file or directory: $source")
            return
        }

        if (source.isRoot || destination.isRoot) throw IOException("Cannot move the root directory")

        if (isSyntheticDirectory(source)) throw IOException("Cannot move a mount point or a directory containing mount points: $source")

        if (isSyntheticDirectory(destination)) throw IOException("Cannot move onto a mount point or a directory containing mount points: $destination")

        val sourceMetadata = metadata(source) ?: throw FileNotFoundException("No such file or directory: $source")

        (val fromStorage = storage, val fromPath = path) = locate(source)
        (val toStorage = storage, val toPath = path) = locate(destination)

        if (fromStorage === toStorage) {
            fromStorage.move(fromPath, toPath)
            return
        }

        val destinationParent = destination.parent ?: throw IOException("Destination parent directory not found: $destination")

        val parentMetadata = metadata(destinationParent) ?: throw IOException("Destination parent directory not found: $destination")

        if (!parentMetadata.isDirectory) throw IOException("Destination parent is not a directory: $destination")

        if (sourceMetadata.isDirectory && source.isAncestorOf(destination)) throw IOException("Cannot move a directory into itself: $source")

        val existing = metadata(destination)
        if (existing != null && (sourceMetadata.isDirectory || existing.isDirectory)) throw IOException("Cannot replace directory: $destination")

        copyTree(source, destination)
        deleteTree(source)
    }

    private fun copyTree(from: VfsPath, to: VfsPath) {
        val metadata = metadata(from) ?: throw FileNotFoundException("No such file or directory: $from")

        if (metadata.isDirectory) {
            mkdir(to)
            for (name in list(from)) copyTree(from / name, to / name)
        }
        else {
            val bytes = source(from).buffered().use { it.readByteArray() }
            sink(to, false).buffered().use { it.write(bytes) }
        }
    }

    private fun deleteTree(path: VfsPath) {
        val metadata = metadata(path) ?: return
        if (metadata.isDirectory) for (name in list(path)) deleteTree(path / name)
        delete(path)
    }
}
