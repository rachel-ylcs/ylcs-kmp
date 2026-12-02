package love.yinlin.compose.ui.node

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.roundToIntSize
import androidx.compose.ui.unit.toSize
import kotlin.math.max
import kotlin.math.min

internal class BlurTargetNode(private var state: BlurState, private var parameters: BlurParameters) : BlurNode(), GlobalPositionAwareModifierNode, LayoutAwareModifierNode {
    private val capture = BackdropCapture()
    private val sourceMapping = Matrix()
    private val rootMapping = Matrix()
    private var effect: BackdropEffect? = null

    internal fun update(newState: BlurState, newParameters: BlurParameters) {
        if (state !== newState) {
            if (isAttached) state.detachTarget(this)
            releaseResources()
            state = newState
            if (isAttached) state.attachTarget(this)
        }
        parameters = newParameters
        invalidateDraw()
    }

    override fun attachBlur() = state.attachTarget(this)

    override fun detachBlur() = state.detachTarget(this)

    internal fun invalidateSource() {
        if (isAttached) invalidateDraw()
    }

    override fun onPlaced(coordinates: LayoutCoordinates) = updatePosition(coordinates)

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) = updatePosition(coordinates)

    private fun updatePosition(value: LayoutCoordinates) {
        coordinates = value
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        val source = state.source
        when {
            !supportsBlur() -> if (source != null) drawRect(parameters.fallbackTint)
            size.width <= 0f || size.height <= 0f -> releaseResources()
            source?.isRecording != true -> {
                val scale = parameters.inputScale
                if (source != null) refreshBackdrop(source, scale)

                val layer = capture.layerFor(size, scale)
                if (layer != null) {
                    val backdrop = effect ?: BackdropEffect(createBlurGrain(this@BlurTargetNode)).also { effect = it }
                    backdrop.install(layer, parameters.radiusPx(density, scale), parameters.effectTint, parameters.noiseFactor, scale)
                    capture.draw(this, layer)
                }
            }
        }
        drawContent()
    }

    private fun ContentDrawScope.refreshBackdrop(source: BlurSourceNode, scale: Float) {
        val frame = source.contentLayer ?: return
        if (frame.isReleased || frame.size.width <= 0 || frame.size.height <= 0) return

        val here = coordinates ?: return
        val there = source.coordinates ?: return
        if (!here.isAttached || !there.isAttached) return
        val context = graphicsContext ?: return

        val root = here.findRootCoordinates()

        check(root === there.findRootCoordinates()) {
            "blurSource and blurTarget must belong to the same Compose layout root."
        }

        sourceMapping.reset()
        here.transformFrom(there, sourceMapping)
        val sourceExtent = sourceMapping.map(Rect(Offset.Zero, there.size.toSize()))

        val available = if (parameters.clipToSource) sourceExtent else {
            rootMapping.reset()
            here.transformFrom(root, rootMapping)
            (val left, val top, val right, val bottom) = rootMapping.map(Rect(Offset.Zero, root.size.toSize()))
            Rect(
                min(left, sourceExtent.left),
                min(top, sourceExtent.top),
                max(right, sourceExtent.right),
                max(bottom, sourceExtent.bottom),
            )
        }

        val viewport = Rect(Offset.Zero, size)
        val radius = parameters.radiusPx(density)
        val crop = (if (radius >= 1f) viewport.inflate(radius) else viewport).intersect(available)
        val scaled = crop.size * scale
        if (!scaled.width.isFinite() || !scaled.height.isFinite()) return
        val pixels = scaled.roundToIntSize()
        if (pixels.width <= 0 || pixels.height <= 0) {
            releaseResources()
            return
        }

        val sourceChanged = capture.isFromAnotherSource(frame)
        val resetEffect = needsBlurInvalidationWorkaround()
        val recorded = capture.record(this, context, frame, source.contentVersion, crop, pixels, scale, parameters.backgroundColor, sourceMapping, resetEffect)
        if (recorded && (sourceChanged || resetEffect)) effect?.invalidate()
    }

    override fun releaseResources() {
        capture.release(graphicsContext)
        effect?.release()
        effect = null
    }
}
