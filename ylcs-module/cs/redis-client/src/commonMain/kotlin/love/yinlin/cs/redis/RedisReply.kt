package love.yinlin.cs.redis

sealed interface RedisReply {
    data class Text(val value: String) : RedisReply
    class Bytes(val value: ByteArray) : RedisReply
    data class Integer(val value: Long) : RedisReply
    data class Array(val values: List<RedisReply>) : RedisReply
    data class Error(val message: String) : RedisReply
    data object NullBulk : RedisReply
    data object NullArray : RedisReply
}
