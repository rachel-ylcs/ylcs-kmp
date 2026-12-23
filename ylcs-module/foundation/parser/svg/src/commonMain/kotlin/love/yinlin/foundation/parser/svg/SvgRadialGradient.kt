package love.yinlin.foundation.parser.svg

data class SvgRadialGradient(
    val children: List<SvgElement> = [],
    val cx: SvgLength? = null,
    val cy: SvgLength? = null,
    val r: SvgLength? = null,
    val fx: SvgLength? = null,
    val fy: SvgLength? = null,
    val fr: SvgLength? = null,
    val gradientUnits: String? = null,
    val gradientTransform: SvgTransform = SvgTransform.Identity,
    val spreadMethod: String? = null,
    val href: String? = null,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement() {
    init {
        require(r == null || r.value >= 0) { "Radial gradient radius must not be negative" }
        require(fr == null || fr.value >= 0) { "Radial gradient focus radius must not be negative" }
    }
}
