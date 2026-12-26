package love.yinlin.cs.redis

internal class RespWriter(private val limit: Int) {
    var bytes = ByteArray(256.coerceAtMost(limit))
        private set
    var size = 0
        private set

    fun clear() {
        size = 0
        if (bytes.size > 64 * 1024) bytes = ByteArray(256)
    }

    fun append(command: RedisCommand, arguments: List<ByteArray>) {
        val count = arguments.size + 1
        val name = command.bytes
        var required = size.toLong() + decimalSize(count) + 3 + bulkSize(name.size)
        for (argument in arguments) required += bulkSize(argument.size)
        require(required <= limit) { "Redis request exceeds the configured byte limit" }
        if (required > bytes.size) {
            val capacity = maxOf(required, bytes.size.toLong() * 2).coerceAtMost(limit.toLong())
            bytes = bytes.copyOf(capacity.toInt())
        }

        writeHeader('*', count)
        writeBulk(name)
        for (argument in arguments) writeBulk(argument)
    }

    private fun decimalSize(value: Int): Int {
        var digits = 1
        var remaining = value
        while (remaining >= 10) {
            remaining /= 10
            digits++
        }
        return digits
    }

    private fun bulkSize(length: Int): Long = length.toLong() + decimalSize(length) + 5

    private fun writeBulk(value: ByteArray) {
        writeHeader('$', value.size)
        value.copyInto(bytes, size)
        size += value.size
        writeCrlf()
    }

    private fun writeHeader(marker: Char, value: Int) {
        bytes[size++] = marker.code.toByte()
        val end = size + decimalSize(value)
        var position = end
        var remaining = value
        do {
            bytes[--position] = ('0'.code + remaining % 10).toByte()
            remaining /= 10
        } while (remaining != 0)
        size = end
        writeCrlf()
    }

    private fun writeCrlf() {
        bytes[size++] = 13
        bytes[size++] = 10
    }
}
