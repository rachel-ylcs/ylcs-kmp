package love.yinlin.compose.ui.node

import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidatePlacement
import androidx.compose.ui.node.updateLayerBlock
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.Job
import love.yinlin.extension.cleaning
import kotlin.math.roundToInt

internal class BlurSourceNode(private var state: BlurState) : BlurNode(), GlobalPositionAwareModifierNode, LayoutAwareModifierNode, LayoutModifierNode {
    internal var contentLayer: GraphicsLayer? = null
        private set
    internal var contentVersion: Long = 0L
        private set
    internal var isRecording: Boolean = false
        private set

    private var hasConsumers = false
    private var replaceLayer = false
    private var refresh: BlurFrameRequests? = null
    private var window: Job? = null

    internal fun update(newState: BlurState) {
        if (state === newState) return

        if (isAttached) state.detachSource(this)
        releaseResources()

        state = newState

        if (isAttached) {
            state.attachSource(this)
            invalidatePlacement()
            invalidateDraw()
        }
    }

    override fun attachBlur() = state.attachSource(this)

    override fun detachBlur() {
        setFrameRefresh(false)
        changeWindowObservation(false)
        state.detachSource(this)
    }

    internal fun updateCaptureDemand() {
        val required = state.hasTargets

        if (hasConsumers != required) {
            hasConsumers = required
            if (!required) releaseResources()
            invalidatePlacement()
            invalidateDraw()
        }

        changeWindowObservation(required)
        setFrameRefresh(required && !hostStopped)
    }

    private fun changeWindowObservation(enabled: Boolean) {
        if (enabled) {
            if (window == null) window = observeBlurWindow()
        }
        else {
            window?.cancel()
            window = null
        }
    }

    private fun setFrameRefresh(enabled: Boolean) {
        if (enabled && needsBlurInvalidationWorkaround()) {
            if (refresh == null) refresh = BlurFrameRequests(coroutineScope, ::publishFrame)
        }
        else {
            refresh?.close()
            refresh = null
        }
    }

    internal fun invalidateCapture() {
        if (isAttached && hasConsumers && !hostStopped) {
            replaceLayer = true
            invalidateDraw()
        }
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val child = measurable.measure(constraints)
        return layout(child.width, child.height) {
            if (hasConsumers) child.placeWithLayer(0, 0)
            else child.place(0, 0)
        }
    }

    override fun onPlaced(coordinates: LayoutCoordinates) = setPosition(coordinates)

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) = setPosition(coordinates)

    private fun setPosition(value: LayoutCoordinates) {
        coordinates = value
        state.invalidateTargets()
    }

    override fun ContentDrawScope.draw() {
        val context = graphicsContext
        if (!hasConsumers || size.minDimension.roundToInt() < 1) discardFrame()
        else if (context != null && supportsBlur()) {
            if (replaceLayer) {
                replaceLayer = false
                discardFrame()
            }

            val previous = contentLayer
            val destination = if (previous == null || previous.isReleased) {
                context.createGraphicsLayer().also { contentLayer = it }
            }
            else previous

            isRecording = true
            cleaning({
                destination.record { this@draw.drawContent() }
            }) {
                isRecording = false
            }

            contentVersion++

            drawLayer(destination)
            state.invalidateTargets()
            refresh?.request()

            return
        }
        drawContent()
    }

    private fun publishFrame() {
        contentVersion++
        state.invalidateTargets()
    }

    private fun discardFrame() {
        val previous = contentLayer ?: return
        contentLayer = null

        if (!previous.isReleased) graphicsContext?.releaseGraphicsLayer(previous)

        publishFrame()
    }

    override fun releaseResources() {
        replaceLayer = false
        discardFrame()
        if (hostStopped) setFrameRefresh(false)
    }

    override fun resetBlur() {
        updateLayerBlock(null)
        invalidatePlacement()
    }

    override fun onHostStopped() {
        setFrameRefresh(false)
    }

    override fun onHostStarted() {
        resetBlur()
        setFrameRefresh(hasConsumers)
        onHostWindowStateChanged()
        state.invalidateTargets()
    }

    override fun onHostWindowStateChanged() {
        if (window != null) invalidateCapture()
    }
}
