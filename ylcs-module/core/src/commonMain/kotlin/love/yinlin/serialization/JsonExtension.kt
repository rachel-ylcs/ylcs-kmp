@file:Suppress("NOTHING_TO_INLINE")
package love.yinlin.serialization

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.*
import love.yinlin.serialization.custom.ByteArraySerializer
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

val GlobalJson = Json {
    prettyPrint = false
    ignoreUnknownKeys = true
}

// Json fetch

inline val JsonElement?.Boolean: Boolean get() = (this as JsonPrimitive).boolean
inline val JsonElement?.BooleanNull: Boolean? get() = (this as? JsonPrimitive)?.booleanOrNull
inline val JsonElement?.Int: Int get() = (this as JsonPrimitive).int
inline val JsonElement?.IntNull: Int? get() = (this as? JsonPrimitive)?.intOrNull
inline val JsonElement?.Long: Long get() = (this as JsonPrimitive).long
inline val JsonElement?.LongNull: Long? get() = (this as? JsonPrimitive)?.longOrNull
inline val JsonElement?.Float: Float get() = (this as JsonPrimitive).float
inline val JsonElement?.FloatNull: Float? get() = (this as? JsonPrimitive)?.floatOrNull
inline val JsonElement?.Double: Double get() = (this as JsonPrimitive).double
inline val JsonElement?.DoubleNull: Double? get() = (this as? JsonPrimitive)?.doubleOrNull
inline val JsonElement?.String: String get() = if (this == JsonNull) error("") else (this as JsonPrimitive).content
inline val JsonElement?.StringNull: String? get() = if (this == JsonNull) null else (this as? JsonPrimitive)?.contentOrNull
inline val JsonElement?.Object: JsonObject get() = this as JsonObject
inline val JsonElement?.ObjectNull: JsonObject? get() = this as? JsonObject
inline val JsonElement?.ObjectEmpty: JsonObject get() = this as? JsonObject ?: buildJsonObject { }
inline val JsonElement?.Array: JsonArray get() = this as JsonArray
inline val JsonElement?.ArrayNull: JsonArray? get() = this as? JsonArray
inline val JsonElement?.ArrayEmpty: JsonArray get() = this as? JsonArray ?: buildJsonArray { }
inline fun JsonObject.obj(key: String): JsonObject = this[key] as JsonObject
inline fun JsonObject.arr(key: String): JsonArray = this[key] as JsonArray

// Json <-> Value

inline fun <reified T> T.toJson(): JsonElement = GlobalJson.encodeToJsonElement(this)
inline fun <T> T.toJson(serializer: SerializationStrategy<T>): JsonElement = GlobalJson.encodeToJsonElement(serializer, this)
inline val Boolean?.json: JsonElement get() = JsonPrimitive(this)
inline val Number?.json: JsonElement get() = JsonPrimitive(this)
inline val String?.json: JsonElement get() = JsonPrimitive(this)
inline val ByteArray?.json: JsonElement get() = this?.toJson(ByteArraySerializer) ?: JsonNull

inline fun <reified T> JsonElement.to(): T = GlobalJson.decodeFromJsonElement(this)
inline fun <T> JsonElement.to(deserializer: DeserializationStrategy<T>): T = GlobalJson.decodeFromJsonElement(deserializer, this)

// Json <-> String

inline val String?.parseJson: JsonElement get() = if (this == null) JsonNull else GlobalJson.parseToJsonElement(this)

// Value <-> String

inline fun <reified T> T.toJsonString(): String = GlobalJson.encodeToString(this)
inline fun <T> T.toJsonString(serializer: SerializationStrategy<T>): String = GlobalJson.encodeToString(serializer, this)

inline fun <reified T> String.parseJsonValue(): T = GlobalJson.decodeFromString(this)
inline fun <T> String.parseJsonValue(deserializer: DeserializationStrategy<T>): T = GlobalJson.decodeFromString(deserializer, this)

// Json DSL

@OptIn(ExperimentalContracts::class)
inline fun jsonArray(init: @JsonBuildDsl JsonArrayScope.() -> Unit): JsonArray {
    contract {
        callsInPlace(init, InvocationKind.EXACTLY_ONCE)
    }
    return buildJsonArray { JsonArrayScope(this).init() }
}

@OptIn(ExperimentalContracts::class)
inline fun jsonObject(init: @JsonBuildDsl JsonObjectScope.() -> Unit): JsonObject {
    contract {
        callsInPlace(init, InvocationKind.EXACTLY_ONCE)
    }
    return buildJsonObject { JsonObjectScope(this).init() }
}
