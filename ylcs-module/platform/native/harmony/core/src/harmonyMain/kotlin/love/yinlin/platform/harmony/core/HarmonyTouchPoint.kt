package love.yinlin.platform.harmony.core

data class HarmonyTouchPoint(
    val id: Int,
    val x: Float,
    val y: Float,
    val pressed: Boolean,
    val pressure: Float
)
