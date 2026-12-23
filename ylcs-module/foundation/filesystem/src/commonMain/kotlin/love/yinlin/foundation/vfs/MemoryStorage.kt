package love.yinlin.foundation.vfs

import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.RawSink
import kotlinx.io.RawSource
import kotlinx.io.files.FileMetadata
import kotlinx.io.files.FileNotFoundException
import kotlinx.io.readByteArray

/**
 * 内存文件树存储。
 *
 * 文件内容直接保存在内存中，目录层级与真实文件系统保持一致。
 */
class MemoryStorage : VfsStorage {
    private sealed interface Node

    private class DirectoryNode(val children: MutableMap<String, Node> = mutableMapOf()) : Node

    private class FileNode(var data: ByteArray = []) : Node

    private class ByteArraySource(private val data: ByteArray) : RawSource {
        private var position = 0
        private var closed = false

        override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
            check(!closed) { "Source is closed" }
            require(byteCount >= 0) { "byteCount must be non-negative" }
            if (byteCount == 0L) return 0
            if (position >= data.size) return -1
            val count = minOf(byteCount, (data.size - position).toLong()).toInt()
            sink.write(data, position, position + count)
            position += count
            return count.toLong()
        }

        override fun close() {
            closed = true
        }
    }

    private class MemorySink(private val node: FileNode, append: Boolean) : RawSink {
        private val chunks: MutableList<ByteArray> = []
        private var closed = false

        init {
            if (append) {
                if (node.data.isNotEmpty()) chunks.add(node.data)
            }
            else node.data = []
        }

        override fun write(source: Buffer, byteCount: Long) {
            check(!closed) { "Sink is closed" }
            require(byteCount in 0L .. source.size) { "Source does not contain $byteCount bytes" }
            var remaining = byteCount
            while (remaining > 0) {
                val count = minOf(remaining, 64L * 1024).toInt()
                val chunk = source.readByteArray(count)
                chunks.add(chunk)
                remaining -= count
            }
        }

        override fun flush() {
            check(!closed) { "Sink is closed" }
            commit()
        }

        override fun close() {
            if (closed) return
            closed = true
            commit()
        }

        private fun commit() {
            when (chunks.size) {
                0 -> node.data = []
                1 -> node.data = chunks[0]
                else -> {
                    var total = 0L
                    for (chunk in chunks) total += chunk.size
                    if (total > Int.MAX_VALUE) throw IOException("File exceeds the maximum in-memory size")
                    val data = ByteArray(total.toInt())
                    var offset = 0
                    for (chunk in chunks) {
                        chunk.copyInto(data, offset)
                        offset += chunk.size
                    }
                    node.data = data
                }
            }
            chunks.clear()
            if (node.data.isNotEmpty()) chunks.add(node.data)
        }
    }

    private val root: DirectoryNode = DirectoryNode()

    private fun nodeAt(path: VfsPath): Node? {
        if (path.isRoot) return root
        var node: Node = root
        for (segment in path.segments) {
            val directory = node as? DirectoryNode ?: return null
            node = directory.children[segment] ?: return null
        }
        return node
    }

    private fun parentDirectory(path: VfsPath): DirectoryNode? {
        val parent = path.parent ?: return null
        return nodeAt(parent) as? DirectoryNode
    }

    override fun metadata(path: VfsPath): FileMetadata? = when (val node = nodeAt(path)) {
        null -> null
        is DirectoryNode -> FileMetadata(isRegularFile = false, isDirectory = true, size = -1L)
        is FileNode -> FileMetadata(isRegularFile = true, isDirectory = false, size = node.data.size.toLong())
    }

    override fun list(path: VfsPath): List<String> {
        val node = nodeAt(path) as? DirectoryNode ?: return []
        return node.children.keys.sorted()
    }

    override fun source(path: VfsPath): RawSource {
        val node = nodeAt(path) ?: throw FileNotFoundException("No such file or directory: $path")
        if (node !is FileNode) throw IOException("Not a regular file: $path")
        return ByteArraySource(node.data)
    }

    override fun sink(path: VfsPath, append: Boolean): RawSink {
        if (path.isRoot) throw IOException("Cannot write to the root directory: $path")
        val parent = parentDirectory(path) ?: throw IOException("Parent directory not found: $path")
        val name = path.name
        val existing = parent.children[name]
        val node = when (existing) {
            null -> FileNode().also { parent.children[name] = it }
            is DirectoryNode -> throw IOException("Is a directory: $path")
            is FileNode -> existing
        }
        return MemorySink(node, append)
    }

    override fun mkdir(path: VfsPath) {
        if (path.isRoot) return
        var directory = root
        var current = VfsPath.Root
        for (segment in path.segments) {
            current = current / segment
            val existing = directory.children[segment]
            directory = when (existing) {
                null -> DirectoryNode().also { directory.children[segment] = it }
                is DirectoryNode -> existing
                is FileNode -> throw IOException("Not a directory: $current")
            }
        }
    }

    override fun delete(path: VfsPath) {
        if (path.isRoot) throw IOException("Cannot delete the root directory")
        val parent = parentDirectory(path) ?: return
        val node = parent.children[path.name] ?: return
        if (node is DirectoryNode && node.children.isNotEmpty()) throw IOException("Directory not empty: $path")
        parent.children.remove(path.name)
    }

    override fun move(source: VfsPath, destination: VfsPath) {
        if (source == destination) {
            if (nodeAt(source) != null) return
            throw FileNotFoundException("No such file or directory: $source")
        }
        if (source.isRoot || destination.isRoot) throw IOException("Cannot move the root directory")

        val node = nodeAt(source) ?: throw FileNotFoundException("No such file or directory: $source")
        if (node is DirectoryNode && source.isAncestorOf(destination)) throw IOException("Cannot move a directory into itself: $source")

        val sourceParent = parentDirectory(source) ?: throw FileNotFoundException("No such file or directory: $source")
        val destinationParent = parentDirectory(destination) ?: throw IOException("Destination parent directory not found: $destination")
        val destinationName = destination.name
        val existing = destinationParent.children[destinationName]
        if (existing != null && (node is DirectoryNode || existing is DirectoryNode)) throw IOException("Cannot replace directory: $destination")

        sourceParent.children.remove(source.name)
        destinationParent.children[destinationName] = node
    }
}
