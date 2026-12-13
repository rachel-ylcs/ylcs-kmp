package love.yinlin.platform.harmony.core

data class HarmonyHistoricalPoint(
    val id: Int,
    val x: Float,
    val y: Float,
    val screenX: Float,
    val screenY: Float,
    val pressure: Float,
    val timeMillis: Long,
)
