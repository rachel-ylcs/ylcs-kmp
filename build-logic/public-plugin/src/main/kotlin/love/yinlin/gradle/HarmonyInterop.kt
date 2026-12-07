package love.yinlin.gradle

import org.jetbrains.kotlin.gradle.plugin.mpp.DefaultCInteropSettings
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

class HarmonyInterop internal constructor() {
    private val interops = NativeInterop()
    internal val names: Set<String> get() = interops.names
    internal val sources = linkedSetOf<String>()

    /** 为鸿蒙注册 CInterop，可声明共享 C/C++ 源目录。 */
    fun cpp(name: String, vararg sources: String, block: DefaultCInteropSettings.() -> Unit = {}) {
        interops.cpp(name, block)
        sources(*sources)
    }

    fun sources(vararg paths: String) { sources += paths }

    internal fun configure(target: KotlinNativeTarget) = interops.configure(target)
}
