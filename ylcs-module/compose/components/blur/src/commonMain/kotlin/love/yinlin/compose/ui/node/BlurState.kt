package love.yinlin.compose.ui.node

import androidx.compose.runtime.Stable

@Stable
class BlurState {
    internal var source: BlurSourceNode? = null
        private set

    private val targets: MutableList<BlurTargetNode> = []

    internal val hasTargets: Boolean get() = targets.isNotEmpty()

    context(node: BlurSourceNode)
    internal fun attachSource() {
        check(source == null || source === node) { "A BlurState can only have one attached blurSource." }
        source = node
        node.updateCaptureDemand()
        invalidateTargets()
    }

    context(node: BlurSourceNode)
    internal fun detachSource() {
        if (source === node) {
            source = null
            invalidateTargets()
        }
    }

    context(node: BlurTargetNode)
    internal fun attachTarget() {
        if (node !in targets) {
            targets += node
            source?.updateCaptureDemand()
        }
    }

    context(node: BlurTargetNode)
    internal fun detachTarget() {
        if (targets.remove(node)) source?.updateCaptureDemand()
    }

    internal fun invalidateTargets() {
        for (target in targets) target.invalidateSource()
    }
}
