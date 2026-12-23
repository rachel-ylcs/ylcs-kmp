package love.yinlin.foundation.fs

import love.yinlin.foundation.PlatformContext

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
}
