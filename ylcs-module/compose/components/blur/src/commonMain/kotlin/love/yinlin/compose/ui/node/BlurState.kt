package love.yinlin.compose.ui.node

import androidx.compose.runtime.Stable

@Stable
class BlurState {
    internal var source: BlurSourceNode? = null
        private set

    private val targets: MutableList<BlurTargetNode> = []

    internal val hasTargets: Boolean get() = targets.isNotEmpty()

    internal fun attachSource(node: BlurSourceNode) {
        check(source == null || source === node) { "A BlurState can only have one attached blurSource." }
        source = node
        node.updateCaptureDemand()
        invalidateTargets()
    }

    internal fun detachSource(node: BlurSourceNode) {
        if (source === node) {
            source = null
            invalidateTargets()
        }
    }

    internal fun attachTarget(node: BlurTargetNode) {
        if (node !in targets) {
            targets += node
            source?.updateCaptureDemand()
        }
    }

    internal fun detachTarget(node: BlurTargetNode) {
        if (targets.remove(node)) source?.updateCaptureDemand()
    }

    internal fun invalidateTargets() {
        for (target in targets) target.invalidateSource()
    }
}
