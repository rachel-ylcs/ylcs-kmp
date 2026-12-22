package love.yinlin.foundation.archive.tar

import kotlinx.io.Sink
import love.yinlin.foundation.archive.ArchiveEntry
import love.yinlin.foundation.archive.ArchiveException
import love.yinlin.foundation.archive.ArchiveReadCursor
import kotlin.time.Instant

internal const val TAR_BLOCK_SIZE = 512
private const val MAX_PAX_SIZE = 1024 * 1024
internal val TAR_ZERO_BLOCK = ByteArray(TAR_BLOCK_SIZE)

internal fun tarPadding(size: Long): Long = (TAR_BLOCK_SIZE - size % TAR_BLOCK_SIZE) % TAR_BLOCK_SIZE

internal class TarHeaders {
    private val global = mutableMapOf<String, String>()

    fun next(input: ArchiveReadCursor): ArchiveEntry? {
        val local = mutableMapOf<String, String>()
        while (true) {
            val header = input.readExact(TAR_BLOCK_SIZE)
            if (header.all { it == 0.toByte() }) {
                if (local.isNotEmpty() || input.readExact(TAR_BLOCK_SIZE).any { it != 0.toByte() }) throw ArchiveException("Invalid TAR end marker")
                return null
            }
            if (number(header, 148, 8) != checksum(header).toLong()) throw ArchiveException("Invalid TAR header checksum")
            val size = number(header, 124, 12)
            val type = header[156].toInt().toChar()
            if (type == 'x' || type == 'g' || type == 'L' || type == 'K') {
                if (size > MAX_PAX_SIZE) throw ArchiveException("TAR extended header exceeds the supported limit")
                val payload = input.readExact(size.toInt())
                when (type) {
                    'x' -> local.putAll(readPax(payload))
                    'g' -> for ((key, value) in readPax(payload)) {
                        if (value.isEmpty()) global.remove(key)
                        else global[key] = value
                    }
                    'L' -> local["path"] = payload.decodeToString().trimEnd('\u0000')
                    'K' -> Unit
                }
                input.skip(tarPadding(size))
                continue
            }

            val attributes = global + local
            if (attributes.keys.any { it.startsWith("GNU.sparse.") } || type == 'S') throw ArchiveException("Sparse TAR entries are unsupported")
            val prefix = if (field(header, 257, 6) == "ustar") field(header, 345, 155) else ""
            val name = field(header, 0, 100)
            val path = attributes["path"]?.takeIf { it.isNotEmpty() } ?: if (prefix.isEmpty()) name else "$prefix/$name"
            if (path.isEmpty()) throw ArchiveException("Empty TAR entry name")
            val effectiveSize = attributes["size"]?.takeIf { it.isNotEmpty() }?.let {
                it.toLongOrNull()?.takeIf { value -> value >= 0 } ?: throw ArchiveException("Invalid PAX size")
            } ?: size
            val kind = when (type) {
                '\u0000', '0', '7' -> ArchiveEntry.Kind.FILE
                '5' -> ArchiveEntry.Kind.DIRECTORY
                else -> ArchiveEntry.Kind.OTHER
            }
            val time = attributes["mtime"]?.takeIf { it.isNotEmpty() }?.let(::paxTime)
                ?: Instant.fromEpochSeconds(number(header, 136, 12))
            return ArchiveEntry(path, kind, effectiveSize, time)
        }
    }

    private fun readPax(bytes: ByteArray): Map<String, String> {
        val result = mutableMapOf<String, String>()
        var offset = 0
        while (offset < bytes.size) {
            var space = offset
            while (space < bytes.size && bytes[space] in 48 .. 57) space++
            if (space == offset || space == bytes.size || bytes[space] != 32.toByte()) throw ArchiveException("Invalid PAX record length")
            val count = bytes.decodeToString(offset, space).toIntOrNull() ?: throw ArchiveException("Invalid PAX record length")
            if (count > bytes.size - offset || count <= space - offset + 2) throw ArchiveException("Invalid PAX record bounds")
            val end = offset + count
            if (bytes[end - 1] != 10.toByte()) throw ArchiveException("Invalid PAX record terminator")
            val record = bytes.decodeToString(space + 1, end - 1)
            val equal = record.indexOf('=')
            if (equal <= 0) throw ArchiveException("Invalid PAX attribute")
            result[record.substring(0, equal)] = record.substring(equal + 1)
            offset = end
        }
        return result
    }

    private fun paxTime(value: String): Instant {
        val whole = value.substringBefore('.').toLongOrNull() ?: throw ArchiveException("Invalid PAX timestamp")
        val fraction = value.substringAfter('.', "")
        if (fraction.any { it !in '0' .. '9' }) throw ArchiveException("Invalid PAX timestamp")
        val nanos = fraction.take(9).padEnd(9, '0').toLong()
        return Instant.fromEpochSeconds(whole, if (value.startsWith('-')) -nanos else nanos)
    }

    private fun number(bytes: ByteArray, start: Int, length: Int): Long {
        if (bytes[start] == 0x80.toByte()) {
            var value = 0L
            for (index in start + 1 ..< start + length) {
                val byte = bytes[index].toUByte().toLong()
                if (value > (Long.MAX_VALUE - byte) / 256) throw ArchiveException("TAR number exceeds Long range")
                value = value * 256 + byte
            }
            return value
        }
        val text = field(bytes, start, length).trim()
        return if (text.isEmpty()) 0 else text.toLongOrNull(8)?.takeIf { it >= 0 } ?: throw ArchiveException("Invalid TAR number")
    }

    private fun field(bytes: ByteArray, start: Int, length: Int): String {
        var end = start
        while (end < start + length && bytes[end] != 0.toByte()) end++
        return bytes.decodeToString(start, end)
    }

    companion object {
        private const val MAX_USTAR_NUMBER = 8589934591L

        private fun checksum(bytes: ByteArray): Int {
            var sum = 0
            for (index in bytes.indices) sum += if (index in 148 .. 155) 32 else bytes[index].toUByte().toInt()
            return sum
        }

        private fun putNumber(bytes: ByteArray, offset: Int, length: Int, value: Long) {
            value.toString(8).padStart(length - 1, '0').encodeToByteArray().copyInto(bytes, offset)
        }

        private fun writeHeader(output: Sink, path: ByteArray, size: Long, time: Long, type: Char, prefix: ByteArray = []) {
            val bytes = ByteArray(TAR_BLOCK_SIZE)
            path.copyInto(bytes)
            prefix.copyInto(bytes, 345)
            putNumber(bytes, 100, 8, if (type == '5') 493 else 420)
            putNumber(bytes, 108, 8, 0)
            putNumber(bytes, 116, 8, 0)
            putNumber(bytes, 124, 12, size)
            putNumber(bytes, 136, 12, time)
            bytes[156] = type.code.toByte()
            "ustar".encodeToByteArray().copyInto(bytes, 257)
            "00".encodeToByteArray().copyInto(bytes, 263)
            putNumber(bytes, 148, 7, checksum(bytes).toLong())
            bytes[155] = 32
            output.write(bytes)
        }

        fun writeEntryHeader(output: Sink, entry: ArchiveEntry) {
            val path = entry.path
            val original = path.encodeToByteArray()
            var name = original
            var prefix = ByteArray(0)
            val attributes = mutableMapOf<String, String>()
            if (original.size > 100) {
                val cut = path.indices.lastOrNull {
                    path[it] == '/' && it < path.lastIndex && path.substring(0, it).encodeToByteArray().size <= 155 &&
                        path.substring(it + 1).encodeToByteArray().size <= 100
                }
                if (cut == null) {
                    attributes["path"] = path
                    name = "PaxEntry".encodeToByteArray()
                }
                else {
                    prefix = path.substring(0, cut).encodeToByteArray()
                    name = path.substring(cut + 1).encodeToByteArray()
                }
            }
            val size = if (entry.size <= MAX_USTAR_NUMBER) entry.size else {
                attributes["size"] = entry.size.toString()
                0L
            }
            val time = entry.modifiedAt?.epochSeconds ?: 0
            val nanos = entry.modifiedAt?.nanosecondsOfSecond ?: 0
            if (time !in 0 .. MAX_USTAR_NUMBER || nanos != 0) {
                attributes["mtime"] = when {
                    nanos == 0 -> time.toString()
                    time < 0 -> "-${-(time + 1)}.${(1_000_000_000 - nanos).toString().padStart(9, '0')}"
                    else -> "$time.${nanos.toString().padStart(9, '0')}"
                }
            }
            if (attributes.isNotEmpty()) {
                val payload = buildString {
                    for ((key, value) in attributes) {
                        val record = " $key=$value\n"
                        val bytes = record.encodeToByteArray().size
                        var count = bytes + 1
                        while (count != bytes + count.toString().length) count = bytes + count.toString().length
                        append(count)
                        append(record)
                    }
                }.encodeToByteArray()
                if (payload.size > MAX_PAX_SIZE) throw ArchiveException("TAR extended header exceeds the supported limit")
                writeHeader(output, "PaxHeaders/entry".encodeToByteArray(), payload.size.toLong(), 0, 'x')
                output.write(payload)
                output.write(TAR_ZERO_BLOCK, 0, tarPadding(payload.size.toLong()).toInt())
            }
            writeHeader(output, name, size, time.coerceIn(0, MAX_USTAR_NUMBER), if (entry.kind == ArchiveEntry.Kind.DIRECTORY) '5' else '0', prefix)
        }
    }
}
