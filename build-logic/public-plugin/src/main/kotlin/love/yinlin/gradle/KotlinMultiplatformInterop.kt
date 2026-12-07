package love.yinlin.gradle

class KotlinMultiplatformInterop internal constructor() : KotlinNativeInterop() {
    internal val desktopSettings = DesktopInterop()
    internal val iosSettings = IosInterop()
    internal val harmonySettings = NativeInterop("src/harmonyMain/cinterop")

    fun desktop(block: DesktopInterop.() -> Unit) {
        desktopSettings.block()
    }

    fun ios(block: IosInterop.() -> Unit) {
        iosSettings.block()
    }

    fun harmony(block: NativeInterop.() -> Unit) {
        harmonySettings.block()
    }
}
