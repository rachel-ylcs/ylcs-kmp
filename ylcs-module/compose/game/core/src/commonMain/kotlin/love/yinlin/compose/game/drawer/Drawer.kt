package love.yinlin.compose.game.drawer

import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.roundToIntSize
import androidx.compose.ui.util.unpackFloat1
import androidx.compose.ui.util.unpackFloat2
import love.yinlin.compose.graphics.Path
import love.yinlin.compose.graphics.roundToIntOffset
import love.yinlin.compose.graphics.translate
import love.yinlin.compose.game.asset.AssetProvider
import love.yinlin.compose.game.font.FontProvider

@Stable
class Drawer internal constructor(
    fontFamilyResolver: FontFamily.Resolver,
    fontProvider: FontProvider,
    assetProvider: AssetProvider,
    localeList: LocaleList,
) : PrepareDrawer(fontFamilyResolver, fontProvider, assetProvider, localeList) {
    @PublishedApi internal var rawScope: DrawScope? = null

    context(scope: DrawScope)
    internal inline fun withRawScope(block: Drawer.() -> Unit) {
        rawScope = scope
        block()
        rawScope = null
    }

    // 拓展函数 - Draw

    fun line(color: Color, start: Offset, end: Offset, style: Stroke, alpha: Float = 1f, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawLine(color = color, start = start, end = end, strokeWidth = style.width, cap = style.cap, pathEffect = style.pathEffect, alpha = alpha, blendMode = blendMode)
    }

    fun line(brush: Brush, start: Offset, end: Offset, style: Stroke, alpha: Float = 1f, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawLine(brush = brush, start = start, end = end, strokeWidth = style.width, cap = style.cap, pathEffect = style.pathEffect, alpha = alpha, blendMode = blendMode)
    }

    fun circle(color: Color, position: Offset, radius: Float, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawCircle(color = color, radius = radius, center = position, alpha = alpha, style = style, blendMode = blendMode)
    }

    fun circle(brush: Brush, position: Offset, radius: Float, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawCircle(brush = brush, radius = radius, center = position, alpha = alpha, style = style, blendMode = blendMode)
    }

    fun oval(color: Color, position: Offset, radiusX: Float, radiusY: Float, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawOval(color = color, topLeft = position.translate(x = -radiusX, y = -radiusY), size = Size(radiusX * 2, radiusY * 2), alpha = alpha, style = style, blendMode = blendMode)
    }

    fun oval(brush: Brush, position: Offset, radiusX: Float, radiusY: Float, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawOval(brush = brush, topLeft = position.translate(x = -radiusX, y = -radiusY), size = Size(radiusX * 2, radiusY * 2), alpha = alpha, style = style, blendMode = blendMode)
    }

    fun rect(color: Color, position: Offset, size: Size, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawRect(color = color, topLeft = position, size = size, alpha = alpha, style = style, blendMode = blendMode)
    }

    fun rect(brush: Brush, position: Offset, size: Size, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawRect(brush = brush, topLeft = position, size = size, alpha = alpha, style = style, blendMode = blendMode)
    }

    fun rect(color: Color, rect: Rect, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawRect(color = color, topLeft = rect.topLeft, size = rect.size, alpha = alpha, style = style, blendMode = blendMode)
    }

    fun rect(brush: Brush, rect: Rect, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawRect(brush = brush, topLeft = rect.topLeft, size = rect.size, alpha = alpha, style = style, blendMode = blendMode)
    }

    fun roundRect(color: Color, radius: Float, position: Offset, size: Size, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawRoundRect(color = color, topLeft = position, size = size, cornerRadius = CornerRadius(radius, radius), alpha = alpha, style = style, blendMode = blendMode)
    }

    fun roundRect(brush: Brush, radius: Float, position: Offset, size: Size, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawRoundRect(brush = brush, topLeft = position, size = size, cornerRadius = CornerRadius(radius, radius), alpha = alpha, style = style, blendMode = blendMode)
    }

    fun roundRect(color: Color, radius: Float, rect: Rect, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawRoundRect(color = color, topLeft = rect.topLeft, size = rect.size, cornerRadius = CornerRadius(radius, radius), alpha = alpha, style = style, blendMode = blendMode)
    }

    fun roundRect(brush: Brush, radius: Float, rect: Rect, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawRoundRect(brush = brush, topLeft = rect.topLeft, size = rect.size, cornerRadius = CornerRadius(radius, radius), alpha = alpha, style = style, blendMode = blendMode)
    }

    fun arc(color: Color, startAngle: Float, sweepAngle: Float, position: Offset, size: Size, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver, useCenter: Boolean = false) {
        rawScope?.drawArc(color = color, startAngle = startAngle, sweepAngle = sweepAngle, useCenter = useCenter, topLeft = position, size = size, alpha = alpha, style = style, blendMode = blendMode)
    }

    fun arc(brush: Brush, startAngle: Float, sweepAngle: Float, position: Offset, size: Size, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver, useCenter: Boolean = false) {
        rawScope?.drawArc(brush = brush, startAngle = startAngle, sweepAngle = sweepAngle, useCenter = useCenter, topLeft = position, size = size, alpha = alpha, style = style, blendMode = blendMode)
    }

    fun quadrilateral(color: Color, area: Array<Offset>, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawPath(path = Path(area), color = color, alpha = alpha, style = style, blendMode = blendMode)
    }

    fun quadrilateral(brush: Brush, area: Array<Offset>, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawPath(path = Path(area), brush = brush, alpha = alpha, style = style, blendMode = blendMode)
    }

    fun path(color: Color, path: Path, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawPath(path = path, color = color, alpha = alpha, style = style, blendMode = blendMode)
    }

    fun path(brush: Brush, path: Path, alpha: Float = 1f, style: DrawStyle = Fill, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawPath(path = path, brush = brush, alpha = alpha, style = style, blendMode = blendMode)
    }

    fun image(image: ImageBitmap, position: Offset, size: Size, alpha: Float = 1f, colorFilter: ColorFilter? = null, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawImage(
            image = image,
            dstOffset = position.roundToIntOffset(),
            dstSize = size.roundToIntSize(),
            alpha = alpha,
            colorFilter = colorFilter,
            blendMode = blendMode,
            filterQuality = FilterQuality.High,
        )
    }

    fun image(image: ImageBitmap, rect: Rect, alpha: Float = 1f, colorFilter: ColorFilter? = null, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawImage(
            image = image,
            dstOffset = rect.topLeft.roundToIntOffset(),
            dstSize = rect.size.roundToIntSize(),
            alpha = alpha,
            colorFilter = colorFilter,
            blendMode = blendMode,
            filterQuality = FilterQuality.High,
        )
    }

    fun image(image: ImageBitmap, src: Rect, dst: Rect, alpha: Float = 1f, colorFilter: ColorFilter? = null, blendMode: BlendMode = BlendMode.SrcOver) {
        rawScope?.drawImage(
            image = image,
            srcOffset = src.topLeft.roundToIntOffset(),
            srcSize = src.size.roundToIntSize(),
            dstOffset = dst.topLeft.roundToIntOffset(),
            dstSize = dst.size.roundToIntSize(),
            alpha = alpha,
            colorFilter = colorFilter,
            blendMode = blendMode,
            filterQuality = FilterQuality.High,
        )
    }

    // 文本绘制

    internal inline fun <Graph : BasicTextGraph> text(
        content: Graph,
        textPosition: Offset,
        textSize: Size,
        textAlign: TextAlign,
        block: (Canvas, Graph) -> Unit,
    ) {
        rawScope?.apply {
            withTransform({
                // 计算文本实际宽度和缩放
                val widthScale = content.widthScale(textSize.height)
                val textWidth = unpackFloat1(widthScale)
                val scale = unpackFloat2(widthScale)
                val actualWidth = textSize.width
                // 计算对齐方式偏移
                val offsetX = when (textAlign) {
                    TextAlign.Start, TextAlign.Unspecified, TextAlign.Left -> 0f
                    TextAlign.Center -> (actualWidth - textWidth) / 2
                    TextAlign.End, TextAlign.Right -> actualWidth - textWidth
                    else -> 0f
                }
                // 偏移
                translate(textPosition.x + offsetX, textPosition.y)
                // 光栅缩放
                scale(scale, scale, Offset.Zero)
            }) {
                block(drawContext.canvas, content)
            }
        }
    }

    fun text(
        content: TextGraph,
        position: Offset,
        size: Size,
        color: Color,
        textAlign: TextAlign = TextAlign.Start
    ) {
        text(content, position, size, textAlign) { canvas, paragraph ->
            paragraph.paint(canvas = canvas, color = color)
        }
    }

    fun text(
        content: TextGraph,
        position: Offset,
        size: Size,
        brush: Brush,
        textAlign: TextAlign = TextAlign.Start,
        alpha: Float = 1f
    ) {
        text(content, position, size, textAlign) { canvas, paragraph ->
            paragraph.paint(canvas = canvas, brush = brush, alpha = alpha)
        }
    }

    fun strokeText(
        content: StrokeTextGraph,
        position: Offset,
        size: Size,
        color: Color,
        strokeColor: Color,
        stroke: Stroke,
        textAlign: TextAlign = TextAlign.Start
    ) {
        text(content, position, size, textAlign) { canvas, paragraph ->
            paragraph.paint(canvas = canvas, color = color, strokeColor = strokeColor, stroke = stroke)
        }
    }

    fun strokeText(
        content: StrokeTextGraph,
        position: Offset,
        size: Size,
        brush: Brush,
        strokeColor: Color,
        stroke: Stroke,
        textAlign: TextAlign = TextAlign.Start,
        alpha: Float = 1f
    ) {
        text(content, position, size, textAlign) { canvas, paragraph ->
            paragraph.paint(canvas = canvas, brush = brush, strokeColor = strokeColor, alpha = alpha, stroke = stroke)
        }
    }

    // 拓展函数 - Transform

    inline fun translate(x: Float, y: Float, block: Drawer.() -> Unit) {
        rawScope?.translate(x, y) { block() }
    }

    inline fun translate(offset: Offset, block: Drawer.() -> Unit) {
        rawScope?.translate(offset.x, offset.y) { block() }
    }

    inline fun scale(ratio: Float, pivot: Offset, block: Drawer.() -> Unit) {
        rawScope?.scale(ratio, ratio, pivot) { block() }
    }

    inline fun scale(x: Float, y: Float, pivot: Offset, block: Drawer.() -> Unit) {
        rawScope?.scale(x, y, pivot) { block() }
    }

    inline fun rotate(degrees: Float, pivot: Offset, block: Drawer.() -> Unit) {
        rawScope?.rotate(degrees, pivot) { block() }
    }

    inline fun clip(position: Offset, size: Size, block: Drawer.() -> Unit) {
        rawScope?.clipRect(left = position.x, top = position.y, right = (position.x + size.width), bottom = (position.y + size.height)) { block() }
    }

    inline fun clip(rect: Rect, block: Drawer.() -> Unit) {
        clip(rect.topLeft, rect.size, block)
    }

    inline fun clip(path: Path, block: Drawer.() -> Unit) {
        rawScope?.clipPath(path) { block() }
    }

    inline fun clipCircle(rect: Rect, block: Drawer.() -> Unit) {
        clip(Path().apply { addOval(rect) }, block)
    }

    inline fun transform(matrix: Matrix, block: Drawer.() -> Unit) {
        rawScope?.withTransform({ transform(matrix) }) { block() }
    }

    inline fun transform(transformBlock: DrawTransform.() -> Unit, block: Drawer.() -> Unit) {
        rawScope?.withTransform(transformBlock) { block() }
    }
}
