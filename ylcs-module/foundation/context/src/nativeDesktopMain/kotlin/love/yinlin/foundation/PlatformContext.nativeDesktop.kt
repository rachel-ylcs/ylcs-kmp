package love.yinlin.foundation

actual class PlatformContext private constructor() {
    companion {
        val Instance = PlatformContext()
    }
}
