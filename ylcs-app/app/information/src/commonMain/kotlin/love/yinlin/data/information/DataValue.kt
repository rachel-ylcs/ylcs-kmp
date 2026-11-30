package love.yinlin.data.information

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.vector.ImageVector

@Stable
sealed interface DataValue {
    @Stable
    data object Empty : DataValue

    @Stable
    data class Instance(val title: String, val value: String, val icon: ImageVector) : DataValue

    companion object {
        operator fun invoke(title: String, value: String, icon: ImageVector): DataValue = Instance(title, value, icon)
    }
}
