package love.yinlin.gradle

class KotlinMultiplatformInterop internal constructor() : KotlinNativeInterop() {
    private val desktopBlocks = mutableListOf<DesktopInterop.() -> Unit>()
    internal val iosSettings = IosInterop()
    internal val harmonySettings = HarmonyInterop()

    fun desktop(block: DesktopInterop.() -> Unit) {
        desktopBlocks.add(block)
    }

    internal fun desktopSources(): List<String> = DesktopInterop().apply { desktopBlocks.forEach { it(this) } }.sources.toList()

    fun ios(block: IosInterop.() -> Unit) {
        iosSettings.block()
    }

    fun harmony(block: HarmonyInterop.() -> Unit) {
        harmonySettings.block()
    }
}
