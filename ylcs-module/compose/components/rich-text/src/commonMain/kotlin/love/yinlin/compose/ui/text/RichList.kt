package love.yinlin.compose.ui.text

import androidx.compose.runtime.Stable
import kotlinx.serialization.json.JsonElement
import love.yinlin.serialization.jsonObject
import love.yinlin.serialization.toJsonString

@Stable
@RichStringDsl
abstract class RichList : RichValue() {
    @PublishedApi
    internal val items: MutableList<RichObject> = []

    final override val json: JsonElement by lazy {
        jsonObject {
            RichArg.Type.value with type
            arr(RichArg.Member.value) {
                for (item in items) add(item.json)
            }
            children()
        }
    }

    final override fun toString(): String = json.toJsonString()

    fun addNode(item: RichObject) { items += item }

    inline fun addListNode(item: RichList, content: RichList.() -> Unit) {
        item.content()
        items += item
    }
}
