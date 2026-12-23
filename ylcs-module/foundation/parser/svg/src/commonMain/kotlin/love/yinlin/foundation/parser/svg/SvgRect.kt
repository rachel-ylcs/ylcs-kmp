package love.yinlin.foundation.parser.svg

data class SvgRect(
    val x: SvgLength,
    val y: SvgLength,
    val width: SvgLength,
    val height: SvgLength,
    val rx: SvgLength? = null,
    val ry: SvgLength? = null,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement() {
    init {
        require(width.value >= 0 && height.value >= 0) { "Rect width and height must not be negative" }
        require(rx == null || rx.value >= 0) { "Rect rx must not be negative" }
        require(ry == null || ry.value >= 0) { "Rect ry must not be negative" }
    }
}
