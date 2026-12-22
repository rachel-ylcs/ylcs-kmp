package love.yinlin.fs.vfs

import kotlin.jvm.JvmInline

/**
 * 规范化后的虚拟文件系统路径，始终为以 `/` 开头的绝对路径。
 *
 * 相邻分隔符会被合并，`.` 被忽略，`..` 向上一级移动并在根目录处截断。
 */
@JvmInline
value class VfsPath private constructor(val value: String) {
    companion {
        val Root = VfsPath("/")

        /**
         * 解析路径。相对路径基于 [workingDirectory] 解析。
         */
        fun parse(path: String, workingDirectory: VfsPath = Root): VfsPath {
            require('\u0000' !in path) { "Path contains NUL: $path" }

            val unified = path.replace('\\', '/')
            val absolute = unified.startsWith('/')
            val segments: MutableList<String> = if (absolute) [] else workingDirectory.segments.toMutableList()

            for (segment in unified.split('/')) {
                when (segment) {
                    "", "." -> {}
                    ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
                    else -> segments.add(segment)
                }
            }

            return VfsPath("/" + segments.joinToString("/"))
        }

        fun resolve(base: VfsPath, vararg parts: String): VfsPath {
            var current = base
            for (part in parts) current = parse(part, current)
            return current
        }
    }

    val isRoot: Boolean get() = value == "/"

    val name: String get() = if (isRoot) "" else value.substringAfterLast('/')

    val parent: VfsPath?
        get() = when {
            isRoot -> null
            value.lastIndexOf('/') == 0 -> Root
            else -> VfsPath(value.substring(0, value.lastIndexOf('/')))
        }

    val segments: List<String> get() = if (isRoot) [] else value.substring(1).split('/')

    /**
     * 是否是 [other] 的严格祖先目录
     */
    fun isAncestorOf(other: VfsPath): Boolean {
        if (this == other) return false
        if (isRoot) return true
        return other.value.length > value.length && other.value.startsWith(value) && other.value[value.length] == '/'
    }

    /**
     * 转为相对于 [base] 的路径，[base] 必须是当前路径的祖先或相同
     */
    fun relativeTo(base: VfsPath): VfsPath {
        if (this == base) return Root
        require(base.isAncestorOf(this)) { "$value is not inside ${base.value}" }
        if (base.isRoot) return this
        return VfsPath(value.substring(base.value.length))
    }

    operator fun div(child: String): VfsPath = parse(child, this)

    override fun toString(): String = value
}
