package love.yinlin.compose.image.svg

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.toSize
import love.yinlin.exception.cleaning

internal class SvgPainter(private val data: SvgImageData, private val textMeasurer: TextMeasurer? = null) : Painter() {
    override val intrinsicSize: Size = data.size.asIntSize.toSize()
    private val viewport = Rect(Offset.Zero, intrinsicSize)

    override fun DrawScope.onDraw() {
        val root = data.root ?: return
        if (size.isEmpty()) return

        clipRect {
            scale(size.width / intrinsicSize.width, size.height / intrinsicSize.height, Offset.Zero) {
                drawNode(root)
            }
        }
    }

    private fun DrawScope.drawNode(node: SvgDrawNode) {
        val canvas = drawContext.canvas
        val clip = node.clip
        val layer = node.layer
        if (clip != null) canvas.save()

        cleaning({
            if (clip != null) canvas.clipPath(clip)
            if (layer != null) canvas.saveLayer(viewport, layer)

            cleaning({
                node.shape?.let { drawShape(it) }
                node.text?.let { drawLabel(it) }
                for (child in node.children) {
                    drawNode(child)
                }
            }) {
                if (layer != null) canvas.restore()
            }
        }) {
            if (clip != null) canvas.restore()
        }
    }

    private fun DrawScope.drawShape(shape: SvgDrawPath) {
        val matrix = shape.matrix
        val canvas = drawContext.canvas
        if (matrix != null) canvas.save()

        cleaning({
            if (matrix != null) canvas.concat(matrix)
            val fill = shape.fill
            val stroke = shape.stroke
            val strokeStyle = shape.strokeStyle
            if (fill != null) drawPath(shape.path, fill, alpha = shape.fillOpacity)
            if (stroke != null && strokeStyle != null) drawPath(shape.path, stroke, alpha = shape.strokeOpacity, style = strokeStyle)
        }) {
            if (matrix != null) canvas.restore()
        }
    }

    private fun DrawScope.drawLabel(text: SvgDrawText) {
        val measurer = textMeasurer ?: return
        val layout = measurer.measure(text.value, style = text.style, softWrap = false, density = Density(1f))
        val shift = when (text.anchor) {
            "middle" -> layout.size.width / 2f
            "end" -> layout.size.width.toFloat()
            else -> 0f
        }
        val canvas = drawContext.canvas
        canvas.save()

        cleaning({
            canvas.concat(text.matrix)
            drawText(layout, topLeft = Offset(text.origin.x - shift, text.origin.y - layout.firstBaseline))
        }) {
            canvas.restore()
        }
    }
}
