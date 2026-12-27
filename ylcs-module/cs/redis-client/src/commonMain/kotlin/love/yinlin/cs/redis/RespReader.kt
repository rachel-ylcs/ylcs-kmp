package love.yinlin.cs.redis

import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable

internal class RespReader(private val receive: suspend (ByteArray, Int, Int) -> Int, private val limit: Int) {
    constructor(input: ByteReadChannel, limit: Int) : this(input::readAvailable, limit)

    private val buffer = ByteArray(8192)
    private var line = ByteArray(64)
    private var position = 0
    private var end = 0
    private var remaining = limit

    private suspend fun read(depth: Int): RedisReply = when (readByte()) {
        '+'.code -> RedisReply.Text(readLine())
        '-'.code -> RedisReply.Error(readLine())
        ':'.code -> RedisReply.Integer(readNumber())
        '$'.code -> readBulk()
        '*'.code -> readArray(depth)
        else -> throw RedisException.Exchange.Protocol("Invalid RESP2 reply type")
    }

    private suspend fun readBulk(): RedisReply {
        val count = readNumber()
        if (count == -1L) return RedisReply.NullBulk
        if (count < 0 || count > remaining.toLong() - 2) throw RedisException.Exchange.Protocol("Invalid or oversized RESP bulk string")
        val value = ByteArray(count.toInt())
        var copied = 0
        remaining -= value.size
        while (copied < value.size) {
            if (position == end && value.size - copied >= buffer.size) {
                val length = receive(value, copied, value.size - copied)
                if (length < 0) throw RedisException.Exchange.Transport()
                copied += length
            }
            else {
                if (position == end) refill()
                val length = minOf(value.size - copied, end - position)
                buffer.copyInto(value, copied, position, position + length)
                position += length
                copied += length
            }
        }
        finishLine()
        return RedisReply.Bytes(value)
    }

    private suspend fun readArray(depth: Int): RedisReply {
        val count = readNumber()
        if (count == -1L) return RedisReply.NullArray
        if (depth >= 32 || count < 0 || count > remaining / 3) throw RedisException.Exchange.Protocol("Invalid or oversized RESP array")
        val values = ArrayList<RedisReply>(minOf(count.toInt(), 1024))
        repeat(count.toInt()) { values.add(read(depth + 1)) }
        return RedisReply.Array(values)
    }

    private suspend fun readLine(): String {
        var length = 0
        var byte = readByte()
        while (byte != 13) {
            if (byte == 10 || length == 64 * 1024) throw RedisException.Exchange.Protocol("Invalid or oversized RESP line")
            if (length == line.size) line = line.copyOf(line.size * 2)
            line[length++] = byte.toByte()
            byte = readByte()
        }
        finishLineFeed()
        return line.decodeToString(endIndex = length)
    }

    private suspend fun readNumber(): Long {
        var byte = readByte()
        val negative = byte == '-'.code
        if (negative || byte == '+'.code) byte = readByte()
        if (byte !in '0'.code .. '9'.code) throw RedisException.Exchange.Protocol("Invalid RESP integer")
        val minimum = if (negative) Long.MIN_VALUE else -Long.MAX_VALUE
        var number = 0L
        do {
            val digit = byte - '0'.code
            if (digit !in 0 .. 9 || number < minimum / 10 || number * 10 < minimum + digit) {
                throw RedisException.Exchange.Protocol("Invalid or oversized RESP integer")
            }
            number = number * 10 - digit
            byte = readByte()
        } while (byte != 13)
        finishLineFeed()
        return if (negative) number else -number
    }

    private suspend fun finishLine() {
        if (readByte() != 13) throw RedisException.Exchange.Protocol("Invalid RESP line terminator")
        finishLineFeed()
    }

    private suspend fun finishLineFeed() {
        if (readByte() != 10) throw RedisException.Exchange.Protocol("Invalid RESP line terminator")
    }

    private suspend fun readByte(): Int {
        if (remaining-- <= 0) throw RedisException.Exchange.Protocol("Redis reply exceeds the configured byte limit")
        if (position == end) refill()
        return buffer[position++].toInt() and 0xff
    }

    private suspend fun refill() {
        position = 0
        do {
            end = receive(buffer, 0, buffer.size)
            if (end < 0) throw RedisException.Exchange.Transport()
        } while (end == 0)
    }

    fun beginExchange() {
        remaining = limit
    }

    suspend fun read(): RedisReply = read(0)
}
