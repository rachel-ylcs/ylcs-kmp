package love.yinlin.compose.ui.text

import androidx.compose.runtime.Stable
import kotlinx.serialization.json.JsonElement
import love.yinlin.serialization.JsonObjectScope
import love.yinlin.serialization.jsonObject

@Stable
abstract class RichValue : RichObject {
    protected abstract fun JsonObjectScope.children()

    override val json: JsonElement by lazy {
        jsonObject {
            RichArg.Type.value with type
            children()
        }
    }
}
