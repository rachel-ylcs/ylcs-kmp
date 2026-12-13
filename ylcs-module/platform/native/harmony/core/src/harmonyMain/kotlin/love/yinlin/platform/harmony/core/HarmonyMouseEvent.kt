package love.yinlin.platform.harmony.core

data class HarmonyMouseEvent(
    val action: UInt,
    val button: UInt,
    val x: Float,
    val y: Float,
    val screenX: Float,
    val screenY: Float,
    val timestamp: Long,
)
