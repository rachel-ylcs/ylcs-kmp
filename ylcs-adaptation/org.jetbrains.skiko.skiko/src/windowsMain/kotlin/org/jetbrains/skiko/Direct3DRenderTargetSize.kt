package org.jetbrains.skiko

private const val DIRECT3D_RENDER_TARGET_GROWTH_ALIGNMENT = 64L

internal data class Direct3DRenderTargetSize(val width: Int, val height: Int)

internal fun direct3DRenderTargetSize(
    currentWidth: Int,
    currentHeight: Int,
    requestedWidth: Int,
    requestedHeight: Int,
): Direct3DRenderTargetSize {
    require(requestedWidth > 0 && requestedHeight > 0)
    return Direct3DRenderTargetSize(
        width = expandedRenderTargetDimension(currentWidth, requestedWidth),
        height = expandedRenderTargetDimension(currentHeight, requestedHeight),
    )
}

private fun expandedRenderTargetDimension(current: Int, requested: Int): Int {
    if (current >= requested) return current
    val currentLong = current.toLong()
    val requestedLong = requested.toLong()
    val expanded = if (current <= 0) requestedLong + maxOf(requestedLong / 2L, DIRECT3D_RENDER_TARGET_GROWTH_ALIGNMENT) else maxOf(requestedLong, currentLong + maxOf(currentLong / 2L, DIRECT3D_RENDER_TARGET_GROWTH_ALIGNMENT))
    return ((expanded + DIRECT3D_RENDER_TARGET_GROWTH_ALIGNMENT - 1L) / DIRECT3D_RENDER_TARGET_GROWTH_ALIGNMENT * DIRECT3D_RENDER_TARGET_GROWTH_ALIGNMENT).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}
