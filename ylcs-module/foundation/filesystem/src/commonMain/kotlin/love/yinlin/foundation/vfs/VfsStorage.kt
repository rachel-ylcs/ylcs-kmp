package love.yinlin.foundation.vfs

import kotlinx.io.RawSink
import kotlinx.io.RawSource
import kotlinx.io.files.FileMetadata

/**
 * 虚拟文件系统的底层存储接口。
 *
 * 所有路径都是规范化后的绝对路径，且以当前存储的根目录 `/` 为基准。
 * 实现无需处理挂载表或相对路径。默认情况下实现不是线程安全的。
 */
interface VfsStorage {
    /**
     * 是否禁止修改
     */
    val isReadOnly: Boolean get() = false

    /**
     * 返回路径对应的元信息，不存在时返回 `null`
     */
    fun metadata(path: VfsPath): FileMetadata?

    /**
     * 返回目录内的直接子项名称，路径不存在或不是目录时返回空列表
     */
    fun list(path: VfsPath): List<String>

    /**
     * 打开文件读取流，文件不存在时抛出 [kotlinx.io.files.FileNotFoundException]，是目录时抛出 [kotlinx.io.IOException]
     */
    fun source(path: VfsPath): RawSource

    /**
     * 打开文件写入流，父目录必须存在且为目录。
     *
     * @param append 为 `true` 时保留原有内容并从末尾写入
     */
    fun sink(path: VfsPath, append: Boolean): RawSink

    /**
     * 创建目录，支持多级目录，目录已存在时忽略
     */
    fun mkdir(path: VfsPath)

    /**
     * 删除文件或空目录，路径不存在时忽略
     */
    fun delete(path: VfsPath)

    /**
     * 移动或重命名文件或目录，目标父目录必须存在
     */
    fun move(source: VfsPath, destination: VfsPath)
}
