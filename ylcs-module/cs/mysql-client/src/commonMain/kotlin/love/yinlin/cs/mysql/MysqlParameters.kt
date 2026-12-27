package love.yinlin.cs.mysql

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.JsonElement
import love.yinlin.cs.mysql.MysqlParameter.*
import love.yinlin.platform.Platform
import love.yinlin.platform.platform
import love.yinlin.serialization.toJsonString
import love.yinlin.time.StandardFormatter

class MysqlParameters private constructor(internal val parameters: List<MysqlParameter>) {
    companion {
        val Empty = MysqlParameters([])

        operator fun of(): MysqlParameters = Empty
        operator fun of(arg: Any?): MysqlParameters = MysqlParameters([convert(arg)])
        operator fun of(vararg args: Any?): MysqlParameters = if (args.isEmpty()) Empty else MysqlParameters(args.map(::convert))

        /**
         * 太可惜了，kotlin 没法像 C++ 那样做到编译期参数匹配重载决议来静态分派
         *
         * 即使用了 inline + reified, 在 when + is 的字节码和二进制反汇编检查下即使加了 opt 优化仍然保留了其他类型的分支
         */
        private fun convert(arg: Any?): MysqlParameter = when (arg) {
            null -> Null
            is String -> Text(arg.encodeToByteArray())
            is Char -> Text(arg.toString().encodeToByteArray())
            is ByteArray -> Binary(arg)
            is Boolean -> Signed(if (arg) 1L else 0L)
            is Double -> if (platform == Platform.WebJs) convertJsNumber(arg) else Floating(arg)
            is Byte, is Short, is Int, is Long -> Signed(arg.toLong())
            is UByte -> Unsigned(arg.toULong())
            is UShort -> Unsigned(arg.toULong())
            is UInt -> Unsigned(arg.toULong())
            is ULong -> Unsigned(arg)
            is Float -> Floating(arg.toDouble())
            is LocalDate -> Text(requireNotNull(StandardFormatter.Date.format(arg)).encodeToByteArray())
            is LocalDateTime -> Text(requireNotNull(StandardFormatter.DateTime.format(arg)).encodeToByteArray())
            is JsonElement -> Text(arg.toJsonString().encodeToByteArray())
            else -> throw IllegalArgumentException("Unsupported MySQL parameter type")
        }

        // Kotlin/JS shares the Number representation for Int, Float and Double passed through Any?.
        // Preserve Int-sized whole numbers as integers and keep every other Number as a double.
        private fun convertJsNumber(value: Double): MysqlParameter {
            val integer = value.toInt()
            return if (value == integer.toDouble() && (integer != 0 || value.toRawBits() != Long.MIN_VALUE)) Signed(integer.toLong())
            else Floating(value)
        }
    }
}
