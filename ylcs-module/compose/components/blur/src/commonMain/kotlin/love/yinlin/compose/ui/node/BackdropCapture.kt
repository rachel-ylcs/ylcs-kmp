package love.yinlin.compose.ui.node

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.roundToIntSize
import androidx.compose.ui.unit.toSize

internal class BackdropCapture {
    private var layer: GraphicsLayer? = null
    private var source: GraphicsLayer? = null
    private var generation = 0L
    private var viewport = Size.Zero
    private var crop = Rect.Zero
    private var scale = 0f
    private var fill = Color.Unspecified
    private val sourceToViewport = Matrix()

    fun isFromAnotherSource(candidate: GraphicsLayer): Boolean = source != null && source !== candidate

    fun record(
        scope: DrawScope,
        context: GraphicsContext,
        source: GraphicsLayer,
        generation: Long,
        crop: Rect,
        pixels: IntSize,
        scale: Float,
        fill: Color,
        mapping: Matrix,
        resetEffect: Boolean,
    ): Boolean {
        if (isFromAnotherSource(source)) release(context)

        val current = layer
        val output = if (current == null || current.isReleased) {
            context.createGraphicsLayer().also {
                it.clip = true
                layer = it
            }
        }
        else {
            if (this.source === source && this.generation == generation && viewport == scope.size &&
                this.crop == crop && this.scale == scale && this.fill == fill &&
                sourceToViewport.values.contentEquals(mapping.values)) return false
            current
        }
        // Android 12 needs a new effect after recording a source; other backends keep their layer effect.
        if (resetEffect) output.renderEffect = null
        viewport = Size.Zero
        output.record(scope, scope.layoutDirection, pixels) {
            drawRect(fill)
            withTransform({
                scale(pixels.width / crop.width, pixels.height / crop.height, Offset.Zero)
                translate(-crop.left, -crop.top)
                transform(mapping)
            }) {
                drawLayer(source)
            }
        }
        output.setRectOutline(size = pixels.toSize())

        this.source = source
        this.generation = generation
        viewport = scope.size
        this.crop = crop
        this.scale = scale
        this.fill = fill
        sourceToViewport.setFrom(mapping)
        return true
    }

    fun layerFor(viewport: Size, scale: Float): GraphicsLayer? {
        val current = layer ?: return null
        if (current.isReleased || this.viewport != viewport) return null
        return if (this.scale == scale || current.size == (crop.size * scale).roundToIntSize()) current else null
    }

    fun draw(scope: DrawScope, image: GraphicsLayer) = with(scope) {
        withTransform({
            clipRect(0f, 0f, size.width, size.height)
            translate(crop.left, crop.top)
            scale(crop.width / image.size.width, crop.height / image.size.height, Offset.Zero)
        }) {
            drawLayer(image)
        }
    }

    fun release(context: GraphicsContext?) {
        val previous = layer
        layer = null
        source = null
        if (previous != null && !previous.isReleased) {
            previous.renderEffect = null
            context?.releaseGraphicsLayer(previous)
        }
    }
}
