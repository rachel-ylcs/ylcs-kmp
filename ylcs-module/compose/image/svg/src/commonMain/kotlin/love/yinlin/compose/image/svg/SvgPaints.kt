package love.yinlin.compose.image.svg

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import love.yinlin.foundation.parser.svg.*
import kotlin.math.hypot

internal class SvgPaints(private val definitions: Map<String, SvgElement>) {
    private class GradientGeometry(userSpace: Boolean, reference: SvgGeometry, bounds: Rect, transform: SvgMatrix) {
        private val geometry = if (userSpace) reference else SvgGeometry(1.0, 1.0)
        val matrix = if (userSpace) transform else SvgMatrix(a = bounds.width.toDouble(), d = bounds.height.toDouble(), e = bounds.left.toDouble(), f = bounds.top.toDouble()) * transform

        fun x(length: SvgLength?, default: Double): Double = geometry.x(length ?: SvgLength(default, SvgLengthUnit.Percent))
        fun y(length: SvgLength?, default: Double): Double = geometry.y(length ?: SvgLength(default, SvgLengthUnit.Percent))
        fun radius(length: SvgLength?): Double = geometry.radius(length ?: SvgLength(50.0, SvgLengthUnit.Percent))
    }

    companion {
        private fun colorComponent(value: String, denominator: Float): Float? {
            val percent = value.endsWith('%')
            val number = value.removeSuffix("%").toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
            return (number / if (percent) 100f else denominator).coerceIn(0f, 1f)
        }

        private val cssColors: Map<String, Color> by lazy {
"""
aliceblue=f0f8ff antiquewhite=faebd7 aqua=00ffff aquamarine=7fffd4 azure=f0ffff
beige=f5f5dc bisque=ffe4c4 black=000000 blanchedalmond=ffebcd blue=0000ff
blueviolet=8a2be2 brown=a52a2a burlywood=deb887 cadetblue=5f9ea0 chartreuse=7fff00
chocolate=d2691e coral=ff7f50 cornflowerblue=6495ed cornsilk=fff8dc crimson=dc143c
cyan=00ffff darkblue=00008b darkcyan=008b8b darkgoldenrod=b8860b darkgray=a9a9a9
darkgreen=006400 darkgrey=a9a9a9 darkkhaki=bdb76b darkmagenta=8b008b darkolivegreen=556b2f
darkorange=ff8c00 darkorchid=9932cc darkred=8b0000 darksalmon=e9967a darkseagreen=8fbc8f
darkslateblue=483d8b darkslategray=2f4f4f darkslategrey=2f4f4f darkturquoise=00ced1 darkviolet=9400d3
deeppink=ff1493 deepskyblue=00bfff dimgray=696969 dimgrey=696969 dodgerblue=1e90ff
firebrick=b22222 floralwhite=fffaf0 forestgreen=228b22 fuchsia=ff00ff gainsboro=dcdcdc
ghostwhite=f8f8ff gold=ffd700 goldenrod=daa520 gray=808080 green=008000
greenyellow=adff2f grey=808080 honeydew=f0fff0 hotpink=ff69b4 indianred=cd5c5c
indigo=4b0082 ivory=fffff0 khaki=f0e68c lavender=e6e6fa lavenderblush=fff0f5
lawngreen=7cfc00 lemonchiffon=fffacd lightblue=add8e6 lightcoral=f08080 lightcyan=e0ffff
lightgoldenrodyellow=fafad2 lightgray=d3d3d3 lightgreen=90ee90 lightgrey=d3d3d3 lightpink=ffb6c1
lightsalmon=ffa07a lightseagreen=20b2aa lightskyblue=87cefa lightslategray=778899 lightslategrey=778899
lightsteelblue=b0c4de lightyellow=ffffe0 lime=00ff00 limegreen=32cd32 linen=faf0e6
magenta=ff00ff maroon=800000 mediumaquamarine=66cdaa mediumblue=0000cd mediumorchid=ba55d3
mediumpurple=9370db mediumseagreen=3cb371 mediumslateblue=7b68ee mediumspringgreen=00fa9a mediumturquoise=48d1cc
mediumvioletred=c71585 midnightblue=191970 mintcream=f5fffa mistyrose=ffe4e1 moccasin=ffe4b5
navajowhite=ffdead navy=000080 oldlace=fdf5e6 olive=808000 olivedrab=6b8e23
orange=ffa500 orangered=ff4500 orchid=da70d6 palegoldenrod=eee8aa palegreen=98fb98
paleturquoise=afeeee palevioletred=db7093 papayawhip=ffefd5 peachpuff=ffdab9 peru=cd853f
pink=ffc0cb plum=dda0dd powderblue=b0e0e6 purple=800080 rebeccapurple=663399
red=ff0000 rosybrown=bc8f8f royalblue=4169e1 saddlebrown=8b4513 salmon=fa8072
sandybrown=f4a460 seagreen=2e8b57 seashell=fff5ee sienna=a0522d silver=c0c0c0
skyblue=87ceeb slateblue=6a5acd slategray=708090 slategrey=708090 snow=fffafa
springgreen=00ff7f steelblue=4682b4 tan=d2b48c teal=008080 thistle=d8bfd8
tomato=ff6347 turquoise=40e0d0 violet=ee82ee wheat=f5deb3 white=ffffff
whitesmoke=f5f5f5 yellow=ffff00 yellowgreen=9acd32
""".trim().split(Regex("\\s+")).associate { entry ->
                entry.substringBefore('=') to Color((0xFF000000L or entry.substringAfter('=').toLong(16)).toInt())
            }
        }

        internal fun localId(value: String?): String? = value?.takeIf { it.startsWith('#') && it.length > 1 }?.substring(1)

        internal fun svgColor(value: String?, current: Color): Color? {
            val text = value?.trim()?.lowercase() ?: return null
            if (text == "none") return null
            if (text == "currentcolor") return current
            if (text == "transparent") return Color.Transparent

            if (text.startsWith('#')) {
                val digits = text.substring(1)
                val color = digits.toLongOrNull(16)?.takeIf { it >= 0 && digits.all { c -> c in '0' .. '9' || c in 'a' .. 'f' } } ?: return null
                return when (digits.length) {
                    3 -> Color((0xFF000000L or ((color shr 8) * 17 shl 16) or ((color shr 4 and 15) * 17 shl 8) or ((color and 15) * 17)).toInt())
                    4 -> Color((((color and 15) * 17 shl 24) or ((color shr 12) * 17 shl 16) or ((color shr 8 and 15) * 17 shl 8) or ((color shr 4 and 15) * 17)).toInt())
                    6 -> Color((0xFF000000L or color).toInt())
                    8 -> Color((((color and 255) shl 24) or (color shr 8)).toInt())
                    else -> null
                }
            }

            if (text.startsWith("rgb(") || text.startsWith("rgba(")) {
                if (!text.endsWith(')')) return null
                val parts = text.substringAfter('(').dropLast(1).split(',', ' ', '/', '\t').filter { it.isNotEmpty() }
                if (parts.size !in 3 .. 4) return null

                return Color(
                    colorComponent(parts[0], 255f) ?: return null,
                    colorComponent(parts[1], 255f) ?: return null,
                    colorComponent(parts[2], 255f) ?: return null,
                    if (parts.size == 3) 1f else colorComponent(parts[3], 1f) ?: return null,
                )
            }

            return cssColors[text]
        }
    }

    fun brush(value: String, currentColor: Color, geometry: SvgGeometry, bounds: Rect): Brush? {
        val url = value.indexOf(')')

        if (value.startsWith("url(") && url >= 0) {
            val id = localId(value.substring(4, url).trim().trim(0x27.toChar(), '"'))
            val gradient = when (val definition = definitions[id]) {
                is SvgLinearGradient -> linear(definition, currentColor, geometry, bounds)
                is SvgRadialGradient -> radial(definition, currentColor, geometry, bounds)
                else -> null
            }
            return gradient ?: svgColor(value.substring(url + 1).trim(), currentColor)?.let(::SolidColor)
        }

        return svgColor(value, currentColor)?.let(::SolidColor)
    }

    private fun linear(gradient: SvgLinearGradient, color: Color, geometry: SvgGeometry, bounds: Rect): Brush? {
        val stops = stops(gradient, color)
        if (stops.size < 2) return stops.lastOrNull()?.second?.let(::SolidColor)

        val userSpace = gradient.gradientUnits == "userSpaceOnUse"
        val space = GradientGeometry(userSpace, geometry, bounds, gradient.gradientTransform.matrix)
        val x1 = space.x(gradient.x1, 0.0)
        val y1 = space.y(gradient.y1, 0.0)
        val dx = space.x(gradient.x2, 100.0) - x1
        val dy = space.y(gradient.y2, 0.0) - y1
        val matrix = space.matrix
        val det = matrix.a * matrix.d - matrix.b * matrix.c
        if (det == 0.0 || dx == 0.0 && dy == 0.0) return SolidColor(stops.last().second)

        (val x, val y) = matrix.apply(x1, y1)
        val nx = (matrix.d * dx - matrix.b * dy) / det
        val ny = (matrix.a * dy - matrix.c * dx) / det
        val length = (dx * dx + dy * dy) / (nx * nx + ny * ny)
        return Brush.linearGradient(
            *stops,
            start = SvgGeometry.svgOffset(x, y),
            end = SvgGeometry.svgOffset(x + nx * length, y + ny * length),
            tileMode = tile(gradient.spreadMethod),
        )
    }

    private fun radial(gradient: SvgRadialGradient, color: Color, geometry: SvgGeometry, bounds: Rect): Brush? {
        val stops = stops(gradient, color)
        if (stops.size < 2) return stops.lastOrNull()?.second?.let(::SolidColor)

        val userSpace = gradient.gradientUnits == "userSpaceOnUse"
        val space = GradientGeometry(userSpace, geometry, bounds, gradient.gradientTransform.matrix)

        (val x, val y) = space.matrix.apply(space.x(gradient.cx, 50.0), space.y(gradient.cy, 50.0))
        val radius = space.radius(gradient.r) * hypot(space.matrix.a, space.matrix.b)
        if (radius <= 0.0) return SolidColor(stops.last().second)

        return Brush.radialGradient(
            *stops,
            center = SvgGeometry.svgOffset(x, y),
            radius = SvgGeometry.svgFloat(radius),
            tileMode = tile(gradient.spreadMethod),
        )
    }

    private fun stops(gradient: SvgElement, color: Color): Array<Pair<Float, Color>> {
        var definition: SvgElement? = gradient
        val visited: MutableList<SvgElement> = []
        while (definition != null && visited.size < 32 && visited.none { it === definition }) {
            visited += definition
            val [children, href] = when (definition) {
                is SvgLinearGradient -> definition.children to definition.href
                is SvgRadialGradient -> definition.children to definition.href
                else -> break
            }

            val stops = children.filterIsInstance<SvgGradientStop>()
            if (stops.isNotEmpty()) {
                var previous = 0f
                val inheritedColor = svgColor(definition.style.color, color) ?: color
                return stops.map { (val offset, val style) ->
                    previous = maxOf(previous, offset.toFloat())
                    val ink = svgColor(style.stopColor ?: definition.style.stopColor, inheritedColor) ?: Color.Black
                    previous to ink.copy(alpha = ink.alpha * (style.stopOpacity ?: definition.style.stopOpacity ?: 1.0).coerceIn(0.0, 1.0).toFloat())
                }.toTypedArray()
            }

            definition = definitions[localId(href)]
        }
        return []
    }

    private fun tile(value: String?): TileMode = when (value) {
        "repeat" -> TileMode.Repeated
        "reflect" -> TileMode.Mirror
        else -> TileMode.Clamp
    }
}
