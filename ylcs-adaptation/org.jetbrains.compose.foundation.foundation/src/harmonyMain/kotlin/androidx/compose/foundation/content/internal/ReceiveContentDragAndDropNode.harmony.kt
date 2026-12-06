package androidx.compose.foundation.content.internal

import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragAndDropTargetModifierNode

@Suppress("FunctionName")
internal actual fun ReceiveContentDragAndDropNode(
    receiveContentConfiguration: ReceiveContentConfiguration,
    dragAndDropRequestPermission: (DragAndDropEvent) -> Unit,
): DragAndDropTargetModifierNode = DragAndDropTargetModifierNode(
    // The host supplies no drag sessions yet. Keep receiveContent safe to compose.
    shouldStartDragAndDrop = { false },
    target = object : DragAndDropTarget {
        override fun onDrop(event: DragAndDropEvent): Boolean = false
    },
)
