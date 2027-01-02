package love.yinlin.compose.platform

import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.ValueElementSequence

inline value class InspectorScope private constructor(private val properties: ValueElementSequence) {
    @PublishedApi internal constructor(info: InspectorInfo) : this(info.properties)

    infix fun String.bind(value: Any?) {
        properties[this] = value
    }
}

inline fun InspectorInfo.inspector(name: String, block: InspectorScope.() -> Unit = {}) {
    this.name = name
    InspectorScope(this).block()
}
