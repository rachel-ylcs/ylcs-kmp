package love.yinlin.cs.mysql

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.nonNullOriginal
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import love.yinlin.serialization.parseJson
import love.yinlin.time.StandardFormatter

internal object MysqlResultConversions {
    enum class Conversion {
        BOOLEAN, NUMBER, STRING, DATE_TIME,
    }

    class Target(
        val conversion: Conversion? = null,
        val direct: Boolean = false,
        val bySource: Map<MysqlType, Conversion>? = null,
    ) {
        fun bind(type: MysqlType): Conversion? = bySource?.get(type) ?: conversion
    }

    private val targets: Map<KSerializer<out Any>, Target> = mapOf(
        Boolean.serializer() to Target(Conversion.BOOLEAN, direct = true),
        Byte.serializer() to Target(Conversion.NUMBER, direct = true),
        Short.serializer() to Target(Conversion.NUMBER, direct = true),
        Int.serializer() to Target(Conversion.NUMBER, direct = true),
        Long.serializer() to Target(Conversion.NUMBER, direct = true),
        UByte.serializer() to Target(Conversion.NUMBER),
        UShort.serializer() to Target(Conversion.NUMBER),
        UInt.serializer() to Target(Conversion.NUMBER),
        ULong.serializer() to Target(Conversion.NUMBER),
        Float.serializer() to Target(Conversion.NUMBER, direct = true),
        Double.serializer() to Target(Conversion.NUMBER, direct = true),
        String.serializer() to Target(Conversion.STRING, direct = true),
        LocalDate.serializer() to Target(direct = true),
        LocalTime.serializer() to Target(direct = true),
        LocalDateTime.serializer() to Target(Conversion.DATE_TIME, direct = true),
    )

    private val conversions: Map<SerialDescriptor, Target> = buildMap {
        for ([serializer, target] in targets) {
            if (target.conversion != null || target.bySource != null) put(serializer.descriptor, target)
        }
    }

    private val directSerializers: Set<KSerializer<*>> = buildSet {
        for ([serializer, target] in targets) {
            if (target.direct) {
                add(serializer)
                add(serializer.nullable)
            }
        }
    }

    operator fun get(descriptor: SerialDescriptor): Target? = conversions[descriptor.nonNullOriginal]

    operator fun contains(serializer: KSerializer<*>): Boolean = serializer in directSerializers

    private val JsonTrue = JsonPrimitive(true)
    private val JsonFalse = JsonPrimitive(false)
    private val StringTrue = JsonPrimitive("true")
    private val StringFalse = JsonPrimitive("false")
    private val IntZero = JsonPrimitive(0)
    private val IntOne = JsonPrimitive(1)

    private fun booleanFromText(value: String): JsonPrimitive? = when (value) {
        "0" -> JsonFalse
        "1" -> JsonTrue
        else -> null
    }

    fun boolean(value: Boolean, conversion: Conversion?): JsonPrimitive = when (conversion) {
        Conversion.NUMBER -> if (value) IntOne else IntZero
        Conversion.STRING -> if (value) StringTrue else StringFalse
        else -> if (value) JsonTrue else JsonFalse
    }

    fun number(value: JsonPrimitive, conversion: Conversion?): JsonPrimitive = when (conversion) {
        Conversion.BOOLEAN -> booleanFromText(value.content) ?: value
        Conversion.STRING -> if (value === JsonNull) value else JsonPrimitive(value.content)
        else -> value
    }

    fun text(type: MysqlType, value: String, conversion: Conversion?): JsonElement = when (type) {
        MysqlType.DECIMAL -> when (conversion) {
            Conversion.BOOLEAN -> booleanFromText(value) ?: JsonUnquotedLiteral(value)
            Conversion.STRING -> JsonPrimitive(value)
            else -> JsonUnquotedLiteral(value)
        }
        MysqlType.DATETIME, MysqlType.TIMESTAMP -> {
            val time = LocalDateTime.parse(value.replace(' ', 'T'))
            val text = StandardFormatter.DateTime.format(time)
            JsonPrimitive(if (conversion == Conversion.DATE_TIME) text?.replaceFirst(' ', 'T') else text)
        }
        MysqlType.JSON -> {
            val e = value.parseJson
            if (e is JsonPrimitive && e !== JsonNull && conversion != null) {
                when (conversion) {
                    Conversion.BOOLEAN -> booleanFromText(e.content) ?: e
                    Conversion.NUMBER -> if (e.isString) e else when (e.content) {
                        "false" -> IntZero
                        "true" -> IntOne
                        else -> e
                    }
                    Conversion.STRING -> if (e.isString) e else JsonPrimitive(e.content)
                    Conversion.DATE_TIME -> if (e.isString && ' ' in e.content) JsonPrimitive(e.content.replaceFirst(' ', 'T')) else e
                }
            } else e
        }
        else -> when (conversion) {
            Conversion.BOOLEAN -> booleanFromText(value) ?: JsonPrimitive(value)
            Conversion.DATE_TIME -> JsonPrimitive(value.replaceFirst(' ', 'T'))
            else -> JsonPrimitive(value)
        }
    }
}
