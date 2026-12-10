package love.yinlin.platform.harmony.core

data class HarmonyTouchEvent(
    val action: HarmonyTouchAction,
    val points: List<HarmonyTouchPoint>,
    val timeMillis: Long
)
