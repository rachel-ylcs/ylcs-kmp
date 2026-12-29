package love.yinlin.foundation.fs

import kotlinx.io.RawSink
import love.yinlin.foundation.PlatformContext

/** 当前平台的文件系统入口。 */
expect object PlatformFileSystem {
    /**
     * 路径分隔符
     */
    val PathSeparator: Char

    /**
     * 换行符
     */
    val LineSeparator: String

    /**
     * App目录
     */
    fun appPath(context: PlatformContext, appName: String): File

    /**
     * 数据目录
     */
    fun dataPath(context: PlatformContext, appName: String): File

    /**
     * 缓存目录
     */
    fun cachePath(context: PlatformContext, appName: String): File

    /**
     * 获取当前工作目录，不支持或读取失败时返回 null。浏览器平台不提供进程工作目录。
     */
    fun getCurrentDirectory(): File?

    /**
     * 设置当前工作目录
     */
    fun setCurrentDirectory(path: File): Boolean

    /** 构建指定路径的文件引用。 */
    fun buildFile(uri: String): File

    /** 以父路径为起点拼接路径段，构建文件引用。 */
    fun buildFile(parent: File, vararg parts: String): File

    /** 推迟提交，由写入作用域根据写入结果统一处理。 */
    internal fun manageFileSink(sink: RawSink)

    /** 在流关闭后完成提交或回滚，并等待平台的异步结果。 */
    internal suspend fun awaitFileSinkClosed(sink: RawSink, failure: Throwable?)
}
