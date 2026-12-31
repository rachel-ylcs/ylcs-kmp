package love.yinlin.foundation.archive.tar

import kotlinx.io.Sink
import love.yinlin.foundation.archive.ArchiveEntry
import love.yinlin.foundation.archive.ArchiveException
import love.yinlin.foundation.archive.ArchiveReadCursor
import kotlin.time.Instant

internal class TarHeaders {
    companion {
        private const val MAX_PAX_SIZE = 1024 * 1024

        internal const val TAR_BLOCK_SIZE = 512

        internal val TAR_ZERO_BLOCK = ByteArray(TAR_BLOCK_SIZE)

        internal fun tarPadding(size: Long): Long = (TAR_BLOCK_SIZE - size % TAR_BLOCK_SIZE) % TAR_BLOCK_SIZE
    }

    private val global = mutableMapOf<String, String>()
    private val header = ByteArray(TAR_BLOCK_SIZE)

    fun next(input: ArchiveReadCursor): ArchiveEntry? {
        var local: MutableMap<String, String>? = null

        while (true) {
            input.readExact(header)
            if (header.all { it == 0.toByte() }) {
                if (!local.isNullOrEmpty()) throw ArchiveException("Invalid TAR end marker")
                input.readExact(header)
                if (header.any { it != 0.toByte() }) throw ArchiveException("Invalid TAR end marker")
                return null
            }

            if (number(header, 148, 8) != checksum(header).toLong()) throw ArchiveException("Invalid TAR header checksum")
            val size = number(header, 124, 12)
            val type = header[156].toInt().toChar()

            if (type == 'x' || type == 'g' || type == 'L' || type == 'K') {
                if (size > MAX_PAX_SIZE) throw ArchiveException("TAR extended header exceeds the supported limit")
                val payload = input.readExact(size.toInt())
                when (type) {
                    'x' -> {
                        val attributes = local ?: mutableMapOf<String, String>().also { local = it }
                        attributes.putAll(readPax(payload))
                    }
                    'g' -> for ((key, value) in readPax(payload)) {
                        if (value.isEmpty()) global.remove(key)
                        else global[key] = value
                    }
                    'L' -> {
                        val attributes = local ?: mutableMapOf<String, String>().also { local = it }
                        attributes["path"] = payload.decodeToString().trimEnd('\u0000')
                    }
                    'K' -> Unit
                }
                input.skip(tarPadding(size))
                continue
            }

            val attributes = if (local == null) global else if (global.isEmpty()) local else global + local
            if (attributes.keys.any { it.startsWith("GNU.sparse.") } || type == 'S') throw ArchiveException("Sparse TAR entries are unsupported")

            val prefix = if (hasUstarMagic(header)) field(header, 345, 155) else ""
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
            val time = attributes["mtime"]?.takeIf { it.isNotEmpty() }?.let(::paxTime) ?: Instant.fromEpochSeconds(number(header, 136, 12))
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

        var value = 0L
        for (index in start ..< start + length) {
            val byte = bytes[index].toInt()
            if (byte == 0) return value
            if (byte !in 48 .. 55) {
                val text = field(bytes, start, length).trim()
                if (text.isEmpty()) return 0
                return text.toLongOrNull(8)?.takeIf { it >= 0 } ?: throw ArchiveException("Invalid TAR number")
            }
            value = (value shl 3) or (byte - 48).toLong()
        }
        return value
    }

    private fun field(bytes: ByteArray, start: Int, length: Int): String {
        var end = start
        while (end < start + length && bytes[end] != 0.toByte()) end++
        return bytes.decodeToString(start, end)
    }

    companion object {
        private const val MAX_USTAR_NUMBER = 8589934591L
        private val USTAR_MAGIC = "ustar".encodeToByteArray()
        private val PAX_HEADER_PATH = "PaxHeaders/entry".encodeToByteArray()
        private val PAX_ENTRY_PATH = "PaxEntry".encodeToByteArray()

        private fun hasUstarMagic(bytes: ByteArray): Boolean {
            for (index in USTAR_MAGIC.indices) if (bytes[257 + index] != USTAR_MAGIC[index]) return false
            return bytes[262] == 0.toByte()
        }

        private fun checksum(bytes: ByteArray): Int {
            var sum = 8 * 32
            for (index in 0 ..< 148) sum += bytes[index].toUByte().toInt()
            for (index in 156 ..< bytes.size) sum += bytes[index].toUByte().toInt()
            return sum
        }

        private fun putNumber(bytes: ByteArray, offset: Int, length: Int, value: Long) {
            var digits = value
            for (index in offset + length - 2 downTo offset) {
                bytes[index] = (48 + (digits and 7).toInt()).toByte()
                digits = digits ushr 3
            }
        }

        private fun writeHeader(output: Sink, bytes: ByteArray, path: ByteArray, size: Long, time: Long, type: Char, prefix: ByteArray = []) {
            bytes.fill(0)
            path.copyInto(bytes)
            prefix.copyInto(bytes, 345)
            putNumber(bytes, 100, 8, if (type == '5') 493 else 420)
            putNumber(bytes, 108, 8, 0)
            putNumber(bytes, 116, 8, 0)
            putNumber(bytes, 124, 12, size)
            putNumber(bytes, 136, 12, time)
            bytes[156] = type.code.toByte()
            USTAR_MAGIC.copyInto(bytes, 257)
            bytes[263] = '0'.code.toByte()
            bytes[264] = '0'.code.toByte()
            putNumber(bytes, 148, 7, checksum(bytes).toLong())
            bytes[155] = 32
            output.write(bytes)
        }

        fun writeEntryHeader(output: Sink, entry: ArchiveEntry, bytes: ByteArray) {
            val path = entry.path
            val original = path.encodeToByteArray()
            var name = original
            var prefix = ByteArray(0)
            val attributes = mutableMapOf<String, String>()

            if (original.size > 100) {
                val cut = path.indices.lastOrNull {
                    path[it] == '/' && it < path.lastIndex && path.substring(0, it).encodeToByteArray().size <= 155 && path.substring(it + 1).encodeToByteArray().size <= 100
                }

                if (cut == null) {
                    attributes["path"] = path
                    name = PAX_ENTRY_PATH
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
                writeHeader(output, bytes, PAX_HEADER_PATH, payload.size.toLong(), 0, 'x')
                output.write(payload)
                output.write(TAR_ZERO_BLOCK, 0, tarPadding(payload.size.toLong()).toInt())
            }

            writeHeader(output, bytes, name, size, time.coerceIn(0, MAX_USTAR_NUMBER), if (entry.kind == ArchiveEntry.Kind.DIRECTORY) '5' else '0', prefix)
        }
    }
}
