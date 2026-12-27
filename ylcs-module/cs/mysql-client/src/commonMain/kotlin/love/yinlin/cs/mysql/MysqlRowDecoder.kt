package love.yinlin.cs.mysql

import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.InternalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.descriptors.nonNullOriginal
import kotlinx.serialization.encoding.AbstractDecoder
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.internal.GeneratedSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull
import love.yinlin.exception.throwing
import love.yinlin.serialization.GlobalJson
import love.yinlin.serialization.parseJson
import love.yinlin.serialization.to
import love.yinlin.time.StandardFormatter
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal class MysqlRowDecoder private constructor(
    private val conversions: Map<String, Conversion>?,
    private val scalarDescriptor: SerialDescriptor? = null,
) {
    fun column(name: String, type: MysqlType, unsigned: Boolean = false): Column =
        Column(name, type, unsigned, conversions?.get(name))

    class Column(
        val name: String,
        val type: MysqlType,
        val unsigned: Boolean,
        private val conversion: Conversion?,
    ) {
        val kind = when (type) {
            MysqlType.BOOLEAN -> Kind.BOOLEAN
            MysqlType.TINYINT, MysqlType.SMALLINT, MysqlType.MEDIUMINT, MysqlType.INT, MysqlType.YEAR -> Kind.INTEGER
            MysqlType.BIGINT -> if (unsigned) Kind.UNSIGNED_BIGINT else Kind.INTEGER
            MysqlType.FLOAT -> Kind.FLOAT
            MysqlType.DOUBLE -> Kind.DOUBLE
            MysqlType.BIT -> Kind.BIT
            MysqlType.BINARY, MysqlType.VARBINARY, MysqlType.BLOB, MysqlType.GEOMETRY -> Kind.BYTES
            else -> Kind.TEXT
        }

        fun boolean(value: Boolean): JsonPrimitive = when (conversion) {
            Conversion.NUMBER -> if (value) one else zero
            Conversion.STRING -> if (value) stringTrue else stringFalse
            else -> if (value) jsonTrue else jsonFalse
        }

        fun number(value: JsonPrimitive): JsonPrimitive = when (conversion) {
            Conversion.BOOLEAN -> booleanFromText(value.content) ?: value
            Conversion.STRING -> if (value === JsonNull) value else JsonPrimitive(value.content)
            else -> value
        }

        fun text(value: String): JsonElement = when (type) {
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
            MysqlType.JSON -> value.parseJson.let {
                if (it is JsonPrimitive && it !== JsonNull && conversion != null) conversion.json(it) else it
            }
            else -> when (conversion) {
                Conversion.BOOLEAN -> booleanFromText(value) ?: JsonPrimitive(value)
                Conversion.DATE_TIME -> JsonPrimitive(value.replaceFirst(' ', 'T'))
                else -> JsonPrimitive(value)
            }
        }
    }

    enum class Kind {
        BOOLEAN, INTEGER, UNSIGNED_BIGINT, FLOAT, DOUBLE, BIT, BYTES, TEXT,
    }

    enum class Conversion {
        BOOLEAN, NUMBER, STRING, DATE_TIME;

        // A SQL JSON column can contain any JSON token, independently of the column's metadata.
        fun json(value: JsonPrimitive): JsonPrimitive = when (this) {
            BOOLEAN -> booleanFromText(value.content) ?: value
            NUMBER -> if (value.isString) value else when (value.content) {
                "false" -> zero
                "true" -> one
                else -> value
            }
            STRING -> if (value.isString) value else JsonPrimitive(value.content)
            DATE_TIME -> if (value.isString && ' ' in value.content) JsonPrimitive(value.content.replaceFirst(' ', 'T')) else value
        }
    }

    companion {
        val Raw = MysqlRowDecoder(null)

        private const val PLAN_CACHE_SIZE = 32
        @OptIn(ExperimentalAtomicApi::class)
        private val plans = AtomicReference<List<Plan>>([])

        private val jsonTrue = JsonPrimitive(true)
        private val jsonFalse = JsonPrimitive(false)
        private val stringTrue = JsonPrimitive("true")
        private val stringFalse = JsonPrimitive("false")
        private val zero = JsonPrimitive(0)
        private val one = JsonPrimitive(1)

        private val scalarSerializers: List<KSerializer<*>> = [
            Boolean.serializer(), Byte.serializer(), Short.serializer(), Int.serializer(), Long.serializer(), String.serializer(),
            Boolean.serializer().nullable, Byte.serializer().nullable, Short.serializer().nullable,
            Int.serializer().nullable, Long.serializer().nullable, String.serializer().nullable,
        ]

        private val targetTypes = mapOf(
            Boolean.serializer().descriptor to Conversion.BOOLEAN,
            Byte.serializer().descriptor to Conversion.NUMBER,
            Short.serializer().descriptor to Conversion.NUMBER,
            Int.serializer().descriptor to Conversion.NUMBER,
            Long.serializer().descriptor to Conversion.NUMBER,
            UByte.serializer().descriptor to Conversion.NUMBER,
            UShort.serializer().descriptor to Conversion.NUMBER,
            UInt.serializer().descriptor to Conversion.NUMBER,
            ULong.serializer().descriptor to Conversion.NUMBER,
            Float.serializer().descriptor to Conversion.NUMBER,
            Double.serializer().descriptor to Conversion.NUMBER,
            String.serializer().descriptor to Conversion.STRING,
            LocalDateTime.serializer().descriptor to Conversion.DATE_TIME,
        )

        fun forResult(descriptor: SerialDescriptor): MysqlRowDecoder = forResult(descriptor, null)

        @OptIn(ExperimentalAtomicApi::class, ExperimentalSerializationApi::class, InternalSerializationApi::class)
        fun forResult(deserializer: DeserializationStrategy<*>): MysqlRowDecoder {
            val snapshot = plans.load()
            snapshot.firstOrNull { it.deserializer === deserializer }?.let { return it.decoder }

            val descriptor = deserializer.descriptor
            val scalarDescriptor = if (deserializer is GeneratedSerializer<*> && descriptor.kind == StructureKind.CLASS &&
                (0 ..< descriptor.elementsCount).none { index -> descriptor.getElementAnnotations(index).any { it is JsonNames } } &&
                deserializer.childSerializers().all { child -> scalarSerializers.any { it == child } }) descriptor else null
            val decoder = forResult(descriptor, scalarDescriptor)
            val updated = buildList<Plan>(PLAN_CACHE_SIZE) {
                add(Plan(deserializer, decoder))
                for (index in 0 ..< minOf(snapshot.size, PLAN_CACHE_SIZE - 1)) add(snapshot[index])
            }
            val _ = plans.compareAndSet(snapshot, updated)
            return decoder
        }

        @OptIn(ExperimentalSerializationApi::class)
        private fun forResult(descriptor: SerialDescriptor, scalarDescriptor: SerialDescriptor?): MysqlRowDecoder {
            if (descriptor.kind != StructureKind.CLASS) return Raw
            val conversions = buildMap {
                for (index in 0 ..< descriptor.elementsCount) {
                    val conversion = targetTypes[descriptor.getElementDescriptor(index).nonNullOriginal] ?: continue
                    put(descriptor.getElementName(index), conversion)
                    val aliases = descriptor.getElementAnnotations(index).firstOrNull { it is JsonNames } as? JsonNames ?: continue
                    for (alias in aliases.names) {
                        if (descriptor.getElementIndex(alias) < 0) put(alias, conversion)
                    }
                }
            }
            return if (conversions.isEmpty() && scalarDescriptor == null) Raw else MysqlRowDecoder(conversions, scalarDescriptor)
        }

        private fun booleanFromText(value: String): JsonPrimitive? = when (value) {
            "0" -> jsonFalse
            "1" -> jsonTrue
            else -> null
        }

        fun unsigned(value: ULong): JsonPrimitive =
            if (value <= Long.MAX_VALUE.toULong()) JsonPrimitive(value.toLong()) else JsonUnquotedLiteral(value.toString())

        fun bytes(value: ByteArray, size: Int = value.size): JsonPrimitive =
            JsonPrimitive(value.toHexString(endIndex = size, format = HexFormat.UpperCase))

        fun <T> decode(row: JsonObject, deserializer: DeserializationStrategy<T>, rowNumber: Int): T =
            throwing({ MysqlException.ResultDecoding(rowNumber, it) }) { row.to(deserializer) }

        inline fun read(
            mode: MysqlResultMode,
            maxRows: Int,
            columns: List<Column>,
            next: () -> Boolean,
            read: (Int, Column) -> JsonElement,
        ): MysqlResponse {
            if (mode === MysqlResultMode.EXECUTION) return MysqlResponse.RowsConsumed

            val batch = mode as? MysqlResultMode.EachRow
            val typed = batch?.typed
            if (typed != null) {
                val scalars = mode.decoder.scalarRows(columns)
                if (scalars != null) {
                    var count = 0
                    while (next()) {
                        if (count == maxRows) throw MysqlException.ResultLimit()
                        for (index in columns.indices) scalars.cells[index] = read(index, columns[index])
                        typed.add(scalars, ++count)
                    }
                    return MysqlResponse.RowsConsumed
                }
            }

            var first: JsonObject? = null
            var count = 0
            var layout: Layout? = null
            var smallCells: Array<JsonElement>? = null
            while (next()) {
                if (batch == null && count == 1) return MysqlResponse.MultipleRows
                if (count == maxRows) throw MysqlException.ResultLimit()

                val row = if (count == 0) {
                    val values = LinkedHashMap<String, JsonElement>(columns.size + columns.size / 3 + 1)
                    for (index in columns.indices) {
                        val column = columns[index]
                        values[column.name] = read(index, column)
                    }
                    JsonObject(values)
                }
                else {
                    val indexed = layout ?: Layout(columns).also { layout = it }
                    if (columns.size <= 4) {
                        val cells = smallCells ?: Array<JsonElement>(4) { JsonNull }.also { smallCells = it }
                        for (index in columns.indices) {
                            cells[index] = read(index, columns[index])
                        }
                        indexed.json(cells[0], cells[1], cells[2], cells[3])
                    }
                    else indexed.json(Array(columns.size) { read(it, columns[it]) })
                }

                if (batch == null) first = row
                else batch.consume(row)
                count++
            }

            return if (batch == null) MysqlResponse.Row(first) else MysqlResponse.RowsConsumed
        }
    }

    private class Plan(val deserializer: DeserializationStrategy<*>, val decoder: MysqlRowDecoder)

    @OptIn(ExperimentalSerializationApi::class)
    internal fun scalarRows(columns: List<Column>): Scalars? {
        val descriptor = scalarDescriptor ?: return null
        val fields = IntArray(columns.size)
        val seen = BooleanArray(descriptor.elementsCount)
        for (index in columns.indices) {
            val field = descriptor.getElementIndex(columns[index].name)
            if (field >= 0) {
                if (seen[field]) return null
                seen[field] = true
            }
            fields[index] = field
        }
        return Scalars(fields, columns)
    }

    internal class TypedRows<T>(private val deserializer: DeserializationStrategy<T>) {
        private val values: MutableList<T> = []
        private var failure: MysqlException.ResultDecoding? = null

        fun add(scalars: Scalars, rowNumber: Int) = add(rowNumber) { scalars.decode(deserializer) }

        fun add(row: JsonObject) = add(values.size + 1) { row.to(deserializer) }

        private inline fun add(rowNumber: Int, decode: () -> T) {
            if (failure == null) {
                try {
                    values.add(throwing({ MysqlException.ResultDecoding(rowNumber, it) }) { decode() })
                }
                catch (error: MysqlException.ResultDecoding) {
                    failure = error
                }
            }
        }

        fun result(): List<T> {
            failure?.let { throw it }
            return values
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    internal class Scalars(private val fields: IntArray, private val columns: List<Column>) : AbstractDecoder() {
        val cells = Array<JsonElement>(fields.size) { JsonNull }
        private var position = -1
        override val serializersModule = GlobalJson.serializersModule

        fun <T> decode(deserializer: DeserializationStrategy<T>): T {
            position = -1
            return deserializer.deserialize(this)
        }

        override fun decodeElementIndex(descriptor: SerialDescriptor): Int {
            while (++position < fields.size) {
                val field = fields[position]
                if (field >= 0) return field
            }
            return CompositeDecoder.DECODE_DONE
        }

        override fun decodeNotNullMark(): Boolean = cells[position] !== JsonNull

        private fun value(): JsonPrimitive = cells[position] as? JsonPrimitive ?: invalidValue()

        private fun invalidValue(): Nothing = throw SerializationException("Invalid value for MySQL result column ${position + 1}")

        override fun decodeBoolean(): Boolean = value().booleanOrNull ?: invalidValue()
        override fun decodeByte(): Byte = decodeLong().takeIf { it in Byte.MIN_VALUE .. Byte.MAX_VALUE }?.toByte() ?: invalidValue()
        override fun decodeShort(): Short = decodeLong().takeIf { it in Short.MIN_VALUE .. Short.MAX_VALUE }?.toShort() ?: invalidValue()
        override fun decodeInt(): Int = decodeLong().takeIf { it in Int.MIN_VALUE .. Int.MAX_VALUE }?.toInt() ?: invalidValue()
        override fun decodeLong(): Long {
            val value = value()
            return when (columns[position].kind) {
                Kind.INTEGER, Kind.UNSIGNED_BIGINT -> value.content.toLongOrNull()
                else -> value.longOrNull
            } ?: invalidValue()
        }
        override fun decodeString(): String = value().takeIf { it.isString }?.content ?: invalidValue()
    }

    internal class Layout(columns: List<Column>) {
        private val positions = LinkedHashMap<String, Int>(columns.size).apply {
            for (index in columns.indices) put(columns[index].name, index)
        }

        fun json(cells: Array<JsonElement>): JsonObject = JsonObject(ArrayRow(positions, cells))

        fun json(first: JsonElement, second: JsonElement, third: JsonElement, fourth: JsonElement): JsonObject =
            JsonObject(SmallRow(positions, first, second, third, fourth))

        private abstract class RowMap(
            val positions: Map<String, Int>,
        ) : AbstractMap<String, JsonElement>() {
            abstract fun valueAt(index: Int): JsonElement

            override val size: Int get() = positions.size
            override fun get(key: String): JsonElement? = positions[key]?.let { valueAt(it) }
            override fun containsKey(key: String): Boolean = positions.containsKey(key)
            override val entries: Set<Map.Entry<String, JsonElement>> get() = RowEntries(this)
        }

        private class ArrayRow(
            positions: Map<String, Int>,
            private val cells: Array<JsonElement>,
        ) : RowMap(positions) {
            override fun valueAt(index: Int): JsonElement = cells[index]
        }

        private class SmallRow(
            positions: Map<String, Int>,
            private val first: JsonElement,
            private val second: JsonElement,
            private val third: JsonElement,
            private val fourth: JsonElement,
        ) : RowMap(positions) {
            override fun valueAt(index: Int): JsonElement = when (index) {
                0 -> first
                1 -> second
                2 -> third
                else -> fourth
            }
        }

        private class RowEntries(private val row: RowMap) : AbstractSet<Map.Entry<String, JsonElement>>() {
            override val size: Int get() = row.size

            override fun contains(element: Map.Entry<String, JsonElement>): Boolean =
                row[element.key]?.let { it == element.value } == true

            override fun iterator(): Iterator<Map.Entry<String, JsonElement>> {
                val iterator = row.positions.entries.iterator()
                return object : Iterator<Map.Entry<String, JsonElement>> {
                    override fun hasNext(): Boolean = iterator.hasNext()
                    override fun next(): Map.Entry<String, JsonElement> {
                        val entry = iterator.next()
                        return RowEntry(entry.key, row.valueAt(entry.value))
                    }
                }
            }
        }

        private class RowEntry(
            override val key: String,
            override val value: JsonElement,
        ) : Map.Entry<String, JsonElement> {
            override fun equals(other: Any?): Boolean =
                other is Map.Entry<*, *> && other.key == key && other.value == value

            override fun hashCode(): Int = key.hashCode() xor value.hashCode()

            override fun toString(): String = "$key=$value"
        }
    }
}
