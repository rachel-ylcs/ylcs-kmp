package love.yinlin.serialization

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlin.jvm.JvmInline

@JvmInline
@JsonBuildDsl
value class JsonObjectScope(@PublishedApi internal val builder: JsonObjectBuilder) {
    @Suppress("UNUSED")
    infix fun String.with(value: Nothing?) = builder.put(this, JsonNull)
    infix fun String.with(value: Boolean) = builder.put(this, value.json)
    infix fun String.with(value: Number) = builder.put(this, value.json)
    infix fun String.with(value: String) = builder.put(this, value.json)
    infix fun String.with(value: JsonElement) = builder.put(this, value)

    inline fun arr(key: String, init: JsonArrayScope.() -> Unit) = builder.put(key, jsonArray(init))
    inline fun obj(key: String, init: JsonObjectScope.() -> Unit) = builder.put(key, jsonObject(init))

    fun merge(obj: JsonObject) {
        for ((key, value) in obj) builder.put(key, value)
    }
}
