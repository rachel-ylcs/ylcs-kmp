package love.yinlin.compose.image.svg

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import love.yinlin.compose.image.core.ImageData
import love.yinlin.compose.image.core.ImageSize
import love.yinlin.foundation.parser.svg.*
import kotlin.math.roundToInt

internal class SvgImageData(override val size: ImageSize, override val byteCount: Long, val root: SvgDrawNode?) : ImageData {
    override val originalSize: ImageSize get() = size
}

internal class SvgDrawNode(
    val children: List<SvgDrawNode>,
    val shape: SvgDrawPath?,
    val clip: Path?,
    val layer: Paint?,
    val text: SvgDrawText? = null,
)

internal class SvgDrawText(val value: String, val origin: Offset, val matrix: Matrix, val style: TextStyle, val anchor: String?)

internal class SvgDrawPath(
    val path: Path,
    val matrix: Matrix?,
    val fill: Brush?,
    val fillOpacity: Float,
    val stroke: Brush?,
    val strokeOpacity: Float,
    val strokeStyle: Stroke?,
)

internal class SvgDrawing(private val document: SvgDocument) {
    private val definitions = HashMap<String, SvgElement>()
    private val paints = SvgPaints(definitions)
    private val references = HashSet<String>()
    private var nodes = 0
    private var segments = 0

    fun build(encodedBytes: Int): SvgImageData {
        val viewBox = document.viewBox
        val naturalWidth = document.width?.takeUnless { it.unit == SvgLengthUnit.Percent }?.let { SvgGeometry.resolve(it, 300.0) }
        val naturalHeight = document.height?.takeUnless { it.unit == SvgLengthUnit.Percent }?.let { SvgGeometry.resolve(it, 150.0) }
        val ratio = viewBox?.let { it.width / it.height }
        val width = naturalWidth ?: naturalHeight?.let { if (ratio == null) null else it * ratio } ?: viewBox?.width ?: 300.0
        val height = naturalHeight ?: naturalWidth?.let { if (ratio == null) null else it / ratio } ?: viewBox?.height ?: 150.0
        require(width.isFinite() && height.isFinite()) { "SVG viewport dimensions are out of range" }
        val scale = minOf(1.0, 32766.0 / maxOf(1.0, width, height))
        val size = ImageSize(maxOf(1, (width * scale).roundToInt()), maxOf(1, (height * scale).roundToInt()))
        if (width <= 0 || height <= 0) return SvgImageData(size, encodedBytes.toLong(), null)

        index(document.root, 0)
        nodes = 0
        val matrix = SvgMatrix(a = size.width / width, d = size.height / height).times(SvgGeometry.viewport(viewBox, width, height, document.preserveAspectRatio))
        val root = compile(document.root, SvgGeometry(viewBox?.width ?: width, viewBox?.height ?: height), matrix, SvgStyle(), 0)
        return SvgImageData(size, encodedBytes + 192L * nodes + 48L * segments, root)
    }

    private fun index(element: SvgElement, depth: Int) {
        checkBudget(depth)
        element.id?.let { if (it !in definitions) definitions[it] = element }
        for (child in children(element)) index(child, depth + 1)
    }

    private fun compile(element: SvgElement, geometry: SvgGeometry, parent: SvgMatrix, inherited: SvgStyle, depth: Int): SvgDrawNode? {
        checkBudget(depth)
        val local = element.style
        if (local.display == "none" || local.opacity == 0.0) return null
        val style = inherit(local, inherited)
        val matrix = parent.times(element.transform.matrix)
        val visible = style.visibility != "hidden" && style.visibility != "collapse"
        val path = if (visible) shape(geometry, element) else null
        val text = if (visible && element is SvgText) prepareText(element, geometry, matrix, style) else null
        val children = when (element) {
            is SvgGroup -> compileChildren(element.children, geometry, matrix, style, depth)
            is SvgAnchor -> compileChildren(element.children, geometry, matrix, style, depth)
            is SvgSwitch -> compileChildren(element.children.take(1), geometry, matrix, style, depth)
            is SvgNestedSvg -> {
                val width = element.width?.let(geometry::x) ?: geometry.width
                val height = element.height?.let(geometry::y) ?: geometry.height
                if (width <= 0 || height <= 0) []
                else {
                    val viewBox = element.viewBox
                    val frame = matrix.times(SvgMatrix(e = geometry.x(element.x), f = geometry.y(element.y)))
                    val viewport = frame.times(SvgGeometry.viewport(viewBox, width, height, element.preserveAspectRatio))
                    val contents = compileChildren(element.children, SvgGeometry(viewBox?.width ?: width, viewBox?.height ?: height), viewport, style, depth)
                    val clip = Path().apply {
                        addRect(svgRect(0.0, 0.0, width, height))
                        transform(frame.composeMatrix())
                    }
                    [SvgDrawNode(contents, null, clip, null)]
                }
            }
            is SvgUse -> compileUse(element, geometry, matrix, style, depth)?.let { [it] } ?: []
            else -> []
        }
        if (path == null && text == null && children.isEmpty()) return null
        val shape = path?.let { prepareShape(it, geometry, matrix, style) }
        val clip = local.clipPath?.let { prepareClip(it, geometry, matrix, path?.getBounds(), style.clipRule, depth) }
        val layer = local.opacity?.takeIf { it < 1.0 }?.let { opacity -> Paint().apply { alpha = opacity.coerceIn(0.0, 1.0).toFloat() } }
        return SvgDrawNode(children, shape, clip, layer, text)
    }

    private fun compileChildren(children: List<SvgElement>, geometry: SvgGeometry, matrix: SvgMatrix, style: SvgStyle, depth: Int): List<SvgDrawNode> =
        children.mapNotNull { compile(it, geometry, matrix, style, depth + 1) }

    private fun compileUse(element: SvgUse, geometry: SvgGeometry, matrix: SvgMatrix, style: SvgStyle, depth: Int): SvgDrawNode? {
        val id = localId(element.href) ?: return null
        val target = definitions[id] ?: return null
        if (!references.add(id)) return null
        try {
            val origin = matrix.times(SvgMatrix(e = geometry.x(element.x), f = geometry.y(element.y)))
            if (target !is SvgSymbol) return compile(target, geometry, origin, style, depth + 1)
            val width = (element.width ?: target.width)?.let(geometry::x) ?: geometry.width
            val height = (element.height ?: target.height)?.let(geometry::y) ?: geometry.height
            return compile(SvgNestedSvg(target.children, width = SvgLength(width), height = SvgLength(height), viewBox = target.viewBox,
                preserveAspectRatio = target.preserveAspectRatio, transform = target.transform, style = target.style), geometry, origin, style, depth + 1)
        }
        finally {
            references.remove(id)
        }
    }

    private fun prepareShape(path: Path, geometry: SvgGeometry, matrix: SvgMatrix, style: SvgStyle): SvgDrawPath {
        path.fillType = if (style.fillRule == "evenodd") PathFillType.EvenOdd else PathFillType.NonZero
        val color = svgColor(style.color, Color.Black) ?: Color.Black
        val bounds = path.getBounds()
        val fill = paints.brush(style.fill ?: "black", color, geometry, bounds)
        val stroke = style.stroke?.let { paints.brush(it, color, geometry, bounds) }
        val width = style.strokeWidth?.let(geometry::radius)?.svgFloat() ?: 1f
        val strokeStyle = if (stroke == null || width <= 0f) null else Stroke(
            width = width,
            miter = (style.strokeMiterLimit?.coerceAtLeast(1.0) ?: 4.0).svgFloat(),
            cap = when (style.strokeLineCap) {
                "round" -> StrokeCap.Round
                "square" -> StrokeCap.Square
                else -> StrokeCap.Butt
            },
            join = when (style.strokeLineJoin) {
                "round" -> StrokeJoin.Round
                "bevel" -> StrokeJoin.Bevel
                else -> StrokeJoin.Miter
            },
            pathEffect = dashEffect(style, geometry),
        )
        return SvgDrawPath(path, matrix.takeUnless { it == SvgMatrix.Identity }?.composeMatrix(),
            fill, opacity(style.fillOpacity), stroke, opacity(style.strokeOpacity), strokeStyle)
    }

    private fun dashEffect(style: SvgStyle, geometry: SvgGeometry): PathEffect? {
        val values = style.strokeDashArray ?: return null
        if (values.isEmpty()) return null
        val intervals = FloatArray(if (values.size % 2 == 0) values.size else values.size * 2) { geometry.radius(values[it % values.size]).svgFloat() }
        if (intervals.none { it > 0f } || intervals.any { it < 0f } || !intervals.sum().isFinite()) return null
        return PathEffect.dashPathEffect(intervals, style.strokeDashOffset?.let(geometry::radius)?.svgFloat() ?: 0f)
    }

    private fun prepareText(element: SvgText, geometry: SvgGeometry, matrix: SvgMatrix, style: SvgStyle): SvgDrawText? {
        val text = buildString { appendText(element.content, 0) }.replace(SVG_TEXT_WHITESPACE, " ").trim(' ')
        if (text.isEmpty()) return null
        require(text.length <= 1_000_000 - segments) { "SVG exceeds the drawing segment budget" }
        segments += text.length
        val fill = svgColor(style.fill ?: "black", svgColor(style.color, Color.Black) ?: Color.Black) ?: return null
        val x = (element.x.firstOrNull()?.let(geometry::x) ?: 0.0) + (element.dx.firstOrNull()?.let(geometry::x) ?: 0.0)
        val y = (element.y.firstOrNull()?.let(geometry::y) ?: 0.0) + (element.dy.firstOrNull()?.let(geometry::y) ?: 0.0)
        val weight = when (style.fontWeight) {
            "bold" -> FontWeight.Bold
            else -> style.fontWeight?.toIntOrNull()?.takeIf { it in 1 .. 1000 }?.let(::FontWeight) ?: FontWeight.Normal
        }
        val rawSize = style.fontSize?.trim()?.lowercase()
        val unit = SvgLengthUnit.entries.firstOrNull { it.symbol.isNotEmpty() && rawSize?.endsWith(it.symbol) == true } ?: SvgLengthUnit.None
        val number = rawSize?.removeSuffix(unit.symbol)?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 } ?: 16.0
        val size = SvgGeometry.resolve(SvgLength(number, unit), 16.0).coerceIn(1.0, 4096.0)
        val font = when (style.fontFamily?.substringBefore(',')?.trim()?.lowercase()) {
            "serif" -> FontFamily.Serif
            "monospace" -> FontFamily.Monospace
            "cursive" -> FontFamily.Cursive
            else -> FontFamily.SansSerif
        }
        val textStyle = TextStyle(
            color = fill.copy(alpha = fill.alpha * opacity(style.fillOpacity)),
            fontSize = size.toFloat().sp,
            fontWeight = weight,
            fontStyle = if (style.fontStyle == "italic" || style.fontStyle == "oblique") FontStyle.Italic else FontStyle.Normal,
            fontFamily = font,
        )
        return SvgDrawText(text, Offset(x.svgFloat(), y.svgFloat()), matrix.composeMatrix(), textStyle, style.textAnchor)
    }

    private fun StringBuilder.appendText(contents: List<SvgTextContent>, depth: Int) {
        require(depth <= 256) { "SVG text exceeds the drawing depth budget" }
        for (content in contents) {
            when (content) {
                is SvgTextLiteral -> append(content.text)
                is SvgTextSpan -> appendText(content.content, depth + 1)
                is SvgTextPath -> Unit
            }
        }
    }

    private fun prepareClip(value: String, geometry: SvgGeometry, matrix: SvgMatrix, bounds: Rect?, rule: String?, depth: Int): Path? {
        if (!value.startsWith("url(") || !value.endsWith(')')) return null
        val id = localId(value.substring(4, value.lastIndex).trim().trim(0x27.toChar(), '"'))
        val clip = definitions[id] as? SvgClipPath ?: return null
        val objectSpace = clip.clipPathUnits == "objectBoundingBox"
        val space = if (objectSpace) SvgGeometry(1.0, 1.0) else geometry
        val frame = if (objectSpace) {
            if (bounds == null || bounds.isEmpty) return null
            matrix.times(SvgMatrix(a = bounds.width.toDouble(), d = bounds.height.toDouble(), e = bounds.left.toDouble(), f = bounds.top.toDouble()))
        }
        else matrix
        val result = Path()
        if ((clip.style.clipRule ?: rule) == "evenodd") result.fillType = PathFillType.EvenOdd
        appendClip(result, clip, space, frame, depth)
        return result
    }

    private fun appendClip(target: Path, element: SvgElement, geometry: SvgGeometry, parent: SvgMatrix, depth: Int) {
        checkBudget(depth)
        if (element.style.display == "none" || element.style.visibility == "hidden") return
        val matrix = parent.times(element.transform.matrix)
        val shape = shape(geometry, element)
        if (shape != null) {
            shape.transform(matrix.composeMatrix())
            target.addPath(shape)
        }
        for (child in children(element)) appendClip(target, child, geometry, matrix, depth + 1)
    }

    private fun shape(geometry: SvgGeometry, element: SvgElement): Path? {
        val count = when (element) {
            is SvgPath -> element.commands.size
            is SvgPolygon -> element.points.size
            is SvgPolyline -> element.points.size
            else -> 1
        }
        require(count <= 1_000_000 - segments) { "SVG exceeds the drawing segment budget" }
        return geometry.path(element)?.also { segments += count }
    }

    private fun checkBudget(depth: Int) {
        require(depth <= 256 && ++nodes <= 100_000) { "SVG exceeds the drawing complexity budget" }
    }

    private fun children(element: SvgElement): List<SvgElement> = when (element) {
        is SvgGroup -> element.children
        is SvgDefs -> element.children
        is SvgSymbol -> element.children
        is SvgAnchor -> element.children
        is SvgSwitch -> element.children
        is SvgNestedSvg -> element.children
        is SvgClipPath -> element.children
        is SvgLinearGradient -> element.children
        is SvgRadialGradient -> element.children
        else -> []
    }

    private fun inherit(style: SvgStyle, parent: SvgStyle): SvgStyle = style.copy(
        fill = style.fill ?: parent.fill,
        fillOpacity = style.fillOpacity ?: parent.fillOpacity,
        fillRule = style.fillRule ?: parent.fillRule,
        stroke = style.stroke ?: parent.stroke,
        strokeOpacity = style.strokeOpacity ?: parent.strokeOpacity,
        strokeWidth = style.strokeWidth ?: parent.strokeWidth,
        strokeLineCap = style.strokeLineCap ?: parent.strokeLineCap,
        strokeLineJoin = style.strokeLineJoin ?: parent.strokeLineJoin,
        strokeMiterLimit = style.strokeMiterLimit ?: parent.strokeMiterLimit,
        strokeDashArray = style.strokeDashArray ?: parent.strokeDashArray,
        strokeDashOffset = style.strokeDashOffset ?: parent.strokeDashOffset,
        color = style.color ?: parent.color,
        visibility = style.visibility ?: parent.visibility,
        clipRule = style.clipRule ?: parent.clipRule,
        fontSize = style.fontSize ?: parent.fontSize,
        fontFamily = style.fontFamily ?: parent.fontFamily,
        fontStyle = style.fontStyle ?: parent.fontStyle,
        fontWeight = style.fontWeight ?: parent.fontWeight,
        textAnchor = style.textAnchor ?: parent.textAnchor,
    )

    private fun opacity(value: Double?): Float = (value ?: 1.0).coerceIn(0.0, 1.0).toFloat()
}

private val SVG_TEXT_WHITESPACE = Regex("[\\t\\r\\n ]+")
