package love.yinlin.compose.ui.node

import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import love.yinlin.compose.platform.inspector

@Stable
fun Modifier.blurSource(state: BlurState): Modifier = this then BlurSourceElement(state)

@Stable
fun Modifier.blurTarget(state: BlurState, parameters: BlurParameters = BlurParameters()): Modifier = this then BlurTargetElement(state, parameters)

@Stable
private data class BlurSourceElement(val state: BlurState) : ModifierNodeElement<BlurSourceNode>() {
    override fun create() = BlurSourceNode(state)

    override fun update(node: BlurSourceNode) = node.update(state)

    override fun InspectorInfo.inspectableProperties() = inspector("blurSource") {
        "state" bind state
    }
}

@Stable
private data class BlurTargetElement(val state: BlurState, val parameters: BlurParameters) : ModifierNodeElement<BlurTargetNode>() {
    override fun create() = BlurTargetNode(state, parameters)

    override fun update(node: BlurTargetNode) = node.update(state, parameters)

    override fun InspectorInfo.inspectableProperties() = inspector("blurTarget") {
        "state" bind state
        "parameters" bind parameters
    }
}
