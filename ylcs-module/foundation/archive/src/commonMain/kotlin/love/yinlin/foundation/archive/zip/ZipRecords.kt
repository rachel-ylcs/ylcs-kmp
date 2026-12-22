package love.yinlin.foundation.archive.zip

import love.yinlin.foundation.archive.ArchiveException
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian
import kotlin.time.Instant

internal const val ZIP_LOCAL = 0x04034b50
internal const val ZIP_CENTRAL = 0x02014b50
internal const val ZIP_END = 0x06054b50
internal const val ZIP_DESCRIPTOR = 0x08074b50
internal const val ZIP_UTF8 = 0x800
internal const val ZIP_HAS_DESCRIPTOR = 8
internal const val ZIP_STORE = 0
internal const val ZIP_DEFLATE = 8
internal const val ZIP_UINT_MAX = 0xffffffffL

internal fun ByteArrayIO.zipShort(offset: Int): Int = readUShort(offset, Endian.LITTLE).toInt()
internal fun ByteArrayIO.zipInt(offset: Int): Int = readInt(offset, Endian.LITTLE)
internal fun ByteArrayIO.zipLong(offset: Int): Long = readUInt(offset, Endian.LITTLE).toLong()
internal fun ByteArrayIO.zipPutShort(offset: Int, value: Int) = writeShort(offset, value.toShort(), Endian.LITTLE)
internal fun ByteArrayIO.zipPutInt(offset: Int, value: Int) = writeInt(offset, value, Endian.LITTLE)

internal fun zipCheck(condition: Boolean, message: String) {
    if (!condition) throw ArchiveException(message)
}

private const val CP437 = "ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜ¢£¥₧ƒáíóúñÑªº¿⌐¬½¼¡«»░▒▓│┤╡╢╖╕╣║╗╝╜╛┐└┴┬├─┼╞╟╚╔╩╦╠═╬╧╨╤╥╙╘╒╓╫╪┘┌█▄▌▐▀αßΓπΣσµτΦΘΩδ∞φε∩≡±≥≤⌠⌡÷≈°∙·√ⁿ²■ "

internal fun zipName(bytes: ByteArray, flags: Int): String {
    if (flags and ZIP_UTF8 != 0) {
        return try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        }
        catch (failure: Exception) {
            throw ArchiveException("Invalid UTF-8 ZIP name", failure)
        }
    }
    return buildString(bytes.size) {
        for (byte in bytes) {
            val value = byte.toUByte().toInt()
            append(if (value < 128) value.toChar() else CP437[value - 128])
        }
    }
}

internal fun zipTime(dos: Int): Instant? {
    val year = 1980 + (dos ushr 25)
    val month = (dos ushr 21) and 15
    val day = (dos ushr 16) and 31
    val hour = (dos ushr 11) and 31
    val minute = (dos ushr 5) and 63
    val second = (dos and 31) * 2
    if (month !in 1 .. 12 || day !in 1 .. 31 || hour > 23 || minute > 59 || second > 59) return null
    return try {
        Instant.parse("${year}-${month.zipPadded()}-${day.zipPadded()}T${hour.zipPadded()}:${minute.zipPadded()}:${second.zipPadded()}Z")
    }
    catch (_: IllegalArgumentException) {
        null
    }
}

private fun Int.zipPadded(): String = toString().padStart(2, '0')

internal fun zipDosTime(time: Instant?): Int {
    if (time == null || time < Instant.parse("1980-01-01T00:00:00Z") ||
        time >= Instant.parse("2108-01-01T00:00:00Z")
    ) return 0x00210000
    val value = time.toString()
    return ((value.substring(0, 4).toInt() - 1980) shl 25) or
        (value.substring(5, 7).toInt() shl 21) or (value.substring(8, 10).toInt() shl 16) or
        (value.substring(11, 13).toInt() shl 11) or (value.substring(14, 16).toInt() shl 5) or
        (value.substring(17, 19).toInt() / 2)
}
