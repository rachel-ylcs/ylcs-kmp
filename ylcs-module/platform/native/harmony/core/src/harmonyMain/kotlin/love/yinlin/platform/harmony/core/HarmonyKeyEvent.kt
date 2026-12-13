package love.yinlin.platform.harmony.core

data class HarmonyKeyEvent(
    val action: HarmonyKeyAction,
    val code: Int,
    val modifiers: ULong,
    val sourceType: UInt = 0U,
    val deviceId: Long = 0L,
    val timestamp: Long = 0L,
    val numLock: Boolean = false,
    val capsLock: Boolean = false,
    val scrollLock: Boolean = false,
)
