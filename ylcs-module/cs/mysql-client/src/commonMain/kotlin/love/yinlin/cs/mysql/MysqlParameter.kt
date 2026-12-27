package love.yinlin.cs.mysql

internal sealed interface MysqlParameter {
    data object Null : MysqlParameter

    data class Text(val bytes: ByteArray) : MysqlParameter {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || this::class != other::class) return false
            other as Text
            if (!bytes.contentEquals(other.bytes)) return false
            return true
        }

        override fun hashCode(): Int = bytes.contentHashCode()
    }

    data class Binary(val bytes: ByteArray) : MysqlParameter {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || this::class != other::class) return false
            other as Binary
            if (!bytes.contentEquals(other.bytes)) return false
            return true
        }

        override fun hashCode(): Int = bytes.contentHashCode()
    }

    data class Signed(val value: Long) : MysqlParameter

    data class Unsigned(val value: ULong) : MysqlParameter

    data class Floating(val value: Double) : MysqlParameter
}
