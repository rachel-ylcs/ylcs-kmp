package love.yinlin.benchmark.fs

import kotlinx.benchmark.*
import kotlinx.io.buffered
import kotlinx.io.writeString
import love.yinlin.foundation.fs.File
import love.yinlin.foundation.vfs.MemoryStorage
import love.yinlin.foundation.vfs.OverlayStorage
import love.yinlin.foundation.vfs.ReadOnlyStorage
import love.yinlin.foundation.vfs.VfsPath
import love.yinlin.foundation.vfs.VirtualFileSystem

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class VfsBenchmark {
    companion {
        const val PATH = "/workspace/projects/2026/./archive/../archive/sample.txt"
        val PAYLOAD: ByteArray = ByteArray(4096) { (it % 251).toByte() }
    }

    private val basePath = VfsPath.parse("/workspace")
    private lateinit var vfs: VirtualFileSystem
    private lateinit var directory: File
    private lateinit var file: File
    private lateinit var overlayDirectory: File
    private lateinit var overlayItem: File
    private lateinit var overlayTemp: File
    private lateinit var overlayVfs: VirtualFileSystem
    private lateinit var overlayStorage: OverlayStorage
    private lateinit var lower: MemoryStorage

    @Setup
    open fun prepare() {
        vfs = VirtualFileSystem()
        directory = vfs.file("/workspace/projects/archive")
        directory.mkdirSync()
        for (i in 0 ..< 64) vfs.file(directory, "item-$i.txt").writeTextSync("item-payload-$i")
        file = vfs.file(directory, "target.bin")
        file.writeByteArraySync(PAYLOAD)

        lower = MemoryStorage()
        lower.mkdir(VfsPath.parse("/overlay"))
        for (i in 0 ..< 64) {
            lower.sink(VfsPath.parse("/overlay/item-$i.txt"), false).buffered().use { it.writeString("lower-payload-$i") }
        }
        overlayStorage = OverlayStorage(ReadOnlyStorage(lower))
        overlayVfs = VirtualFileSystem(overlayStorage)
        overlayVfs.file("/overlay/written.txt").writeTextSync("upper")
        overlayDirectory = overlayVfs.file("/overlay")
        overlayItem = overlayVfs.file("/overlay/item-32.txt")
        overlayTemp = overlayVfs.file("/overlay/temp.txt")
    }

    @Benchmark
    open fun resolvePath(): Int = VfsPath.parse(PATH, basePath).value.length

    @Benchmark
    open fun writeFile(): Int = if (file.writeByteArraySync(PAYLOAD)) PAYLOAD.size else 0

    @Benchmark
    open fun readFile(): Int = file.readByteArraySync()?.size ?: 0

    @Benchmark
    open fun listDirectory(): Int = directory.listSync().size

    @Benchmark
    open fun overlayReadLower(): Int = overlayItem.readTextSync()?.length ?: 0

    @Benchmark
    open fun overlayListMerged(): Int = overlayDirectory.listSync().size

    @Benchmark
    open fun overlayWriteAndDelete(): Int {
        if (!overlayTemp.writeTextSync("temp")) return 0
        overlayTemp.deleteSync()
        return if (overlayTemp.existsSync()) 0 else 1
    }
}
