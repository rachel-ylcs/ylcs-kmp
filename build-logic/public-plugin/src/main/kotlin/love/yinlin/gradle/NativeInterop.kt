package love.yinlin.gradle

import org.gradle.api.file.Directory
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.DefaultCInteropSettings

class NativeInterop internal constructor() {
    private val actions = mutableListOf<KotlinNativeTarget.() -> Unit>()
    internal val names = linkedSetOf<String>()
    private val sourceDirectories = mutableListOf<() -> Directory>()

    /** 为桌面 Kotlin/Native 的 CMake 构建提供额外源码目录。 */
    fun sources(directory: () -> Directory) {
        sourceDirectories.add(directory)
    }

    internal fun resolveSources(): List<Directory> = sourceDirectories.map { it() }.distinct()

    /**
     * 注册 main compilation 的 CInterop，
     *
     * 所属源集中的定义会自动注册。此处可补充编译选项或指定外部定义文件。
     *
     * 同名配置按声明顺序合并
     */
    fun cpp(name: String, block: DefaultCInteropSettings.() -> Unit = {}) {
        names.add(name)
        actions += {
            val interops = compilations.getByName("main").cinterops
            val interop = interops.maybeCreate(name)
            interop.block()
        }
    }

    fun windows(block: NativeInterop.() -> Unit) = platform("mingw_x64", block)

    fun linux(block: NativeInterop.() -> Unit) = platform("linux_x64", block)

    fun macos(block: NativeInterop.() -> Unit) = platform("macos_arm64", block)

    private fun platform(target: String, block: NativeInterop.() -> Unit) {
        val settings = NativeInterop().apply(block)
        actions += {
            if (konanTarget.name == target) settings.configure(this)
        }
    }

    internal fun configure(target: KotlinNativeTarget) {
        for (action in actions) target.action()
    }
}
