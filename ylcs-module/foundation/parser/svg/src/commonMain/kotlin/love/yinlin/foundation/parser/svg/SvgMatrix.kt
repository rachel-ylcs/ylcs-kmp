package love.yinlin.foundation.parser.svg

/**
 * 2D 仿射矩阵，按 SVG 顺序 `[a, b, c, d, e, f]` 表示：
 *
 * `x' = a * x + c * y + e`，`y' = b * x + d * y + f`
 */
data class SvgMatrix(
    val a: Double = 1.0,
    val b: Double = 0.0,
    val c: Double = 0.0,
    val d: Double = 1.0,
    val e: Double = 0.0,
    val f: Double = 0.0,
) {
    companion {
        val Identity: SvgMatrix = SvgMatrix()
    }

    operator fun times(other: SvgMatrix): SvgMatrix = SvgMatrix(
        a = a * other.a + c * other.b,
        b = b * other.a + d * other.b,
        c = a * other.c + c * other.d,
        d = b * other.c + d * other.d,
        e = a * other.e + c * other.f + e,
        f = b * other.e + d * other.f + f,
    )

    fun apply(x: Double, y: Double): SvgPoint = SvgPoint(a * x + c * y + e, b * x + d * y + f)

    fun apply(point: SvgPoint): SvgPoint = apply(point.x, point.y)
}
