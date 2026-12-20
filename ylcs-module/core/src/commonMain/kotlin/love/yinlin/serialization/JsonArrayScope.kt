package love.yinlin.serialization

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlin.jvm.JvmInline

@JvmInline
@JsonBuildDsl
value class JsonArrayScope(@PublishedApi internal val builder: JsonArrayBuilder) {
    @Suppress("UNUSED")
    fun add(value: Nothing?) = builder.add(JsonNull)
    fun add(value: Boolean) = builder.add(value.json)
    fun add(value: Number) = builder.add(value.json)
    fun add(value: String) = builder.add(value.json)
    fun add(value: JsonElement) = builder.add(value)

    inline fun arr(init: JsonArrayScope.() -> Unit) = builder.add(jsonArray(init))
    inline fun obj(init: JsonObjectScope.() -> Unit) = builder.add(jsonObject(init))

    fun merge(arr: JsonArray) {
        for (value in arr) builder.add(value)
    }
}
