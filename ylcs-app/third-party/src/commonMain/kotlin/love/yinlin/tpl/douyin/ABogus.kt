package love.yinlin.tpl.douyin

import love.yinlin.encoding.Encoding
import love.yinlin.encoding.convert
import love.yinlin.extension.DateEx
import love.yinlin.foundation.cryptography.RC4
import love.yinlin.foundation.cryptography.SM3
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian
import love.yinlin.time.Clock
import kotlin.random.Random

object ABogus {
    // 最终输出码表（_S4）
    private const val S4 = "Dkdpgh2ZmsQB80/MfvV36XI1R45-WUAlEixNLwoqYTOPuzKFjJnry79HbGcaStCe"
    // UA 摘要码表（_S3）
    private const val S3 = "ckdp1h4ZKsUB80/Mfvw36XIgR25+WQAlEi7NLboqYTOPuzmFjJnryx9HVGDaStCe"
    // 固定窗口指纹（innerWidth|innerHeight|outerWidth|...|platform）
    private const val WINDOW_ENV = "1536|747|1536|834|0|30|0|0|1536|834|1536|864|1525|747|24|24|Win32"
    private const val AID = 6383
    private const val PAGE_ID = 6241

    private val rc4Ua = RC4([0, 1, 14])
    private val rc4Y = RC4(['y'.code.toByte()])

    private val windowEnv = WINDOW_ENV.convert()
    private val cusDigest = SM3().let { it.encode(it.encode("cus")) }
    private val defaultUaDigest by lazy { userAgentDigest(SM3(), DouyinEncoder.USER_AGENT) }
    private val checksumFields: IntArray = [18, 20, 26, 30, 38, 40, 42, 21, 27, 31, 35, 39, 41, 43, 22, 28, 32, 36, 23, 29, 33, 37, 44, 45, 46, 47, 48, 52, 53, 54, 55, 57, 58, 59, 60, 65, 66, 70, 71]
    private val payloadFields: IntArray = [
        18, 20, 52, 26, 30, 34, 58, 38, 40, 53, 42, 21, 27, 54, 55, 31,
        35, 57, 39, 41, 43, 22, 28, 32, 60, 36, 23, 29, 33, 37, 44, 45,
        59, 46, 47, 48, 49, 50, 24, 25, 65, 66, 70, 71
    ]

    /**
     * 计算 `a_bogus`。
     * @param query 完整 query string（不含 a_bogus 本身）
     * @param userAgent 必须与请求头里的 User-Agent 一致，否则 UA 摘要对不上
     */
    fun sign(query: String, userAgent: String): String = sign(query, userAgent, { Random.nextDouble() }, { Clock.CurrentLong })

    /**
     * 冻结变异体：注入固定的时间与随机源，用于与 Python 参考实现逐字节对拍
     */
    internal fun sign(query: String, userAgent: String, random: () -> Double, clock: () -> Long): String {
        // 前缀 12 个字符由随机数决定（4 字节 × 3 组）
        var result = randomStr(random() * 10000, random() * 10000, random() * 10000)
        result += rc4BbStr(query, userAgent, clock)
        return resultEncrypt(result, S4) + "="
    }

    private fun randomStr(r1: Double, r2: Double, r3: Double): String = buildString(12) {
        appendRandom(r1.toInt(), 3, 45)
        appendRandom(r2.toInt(), 1, 0)
        appendRandom(r3.toInt(), 1, 5)
    }

    private fun StringBuilder.appendRandom(value: Int, first: Int, second: Int) {
        append(((value and 170) or (first and 85)).toChar())
        append(((value and 85) or (first and 170)).toChar())
        val high = value shr 8
        append(((high and 170) or (second and 85)).toChar())
        append(((high and 85) or (second and 170)).toChar())
    }

    private fun userAgentDigest(sm3: SM3, userAgent: String): ByteArray {
        val encoded = rc4Ua.encode(userAgent).convert(Encoding.LATIN1)
        return sm3.encode(resultEncrypt(encoded, S3))
    }

    private fun rc4BbStr(urlSearchParams: String, userAgent: String, clock: () -> Long): String {
        // 时间戳按 64 位保留：b[24]/b[25] 取的是 2^32、2^40 位以上的高字节
        val startTime = clock()
        val endTime = clock()

        val sm3 = SM3()
        val urlSearchParamsList = sm3.encode(sm3.encode(urlSearchParams + "cus"))
        val ua = if (userAgent == DouyinEncoder.USER_AGENT) defaultUaDigest else userAgentDigest(sm3, userAgent)

        val startHigh = (startTime / 4294967296L).toInt()
        val startHigher = (startTime / 1099511627776L).toInt()
        val endHigh = (endTime / 4294967296L).toInt()
        val endHigher = (endTime / 1099511627776L).toInt()

        val fields = ByteArrayIO(72).apply {
            writeByte(18, 44)
            writeInt(20, startTime.toInt())
            writeByte(24, startHigh.toByte())
            writeByte(25, startHigher.toByte())
            writeInt(26, 0)
            writeShort(30, 1)
            writeShort(32, 0)
            writeInt(34, 14)
            writeByteArray(38, urlSearchParamsList, 21, 23)
            writeByteArray(40, cusDigest, 21, 23)
            writeByteArray(42, ua, 23, 25)
            writeInt(44, endTime.toInt())
            writeByte(48, 3)
            writeByte(49, endHigh.toByte())
            writeByte(50, endHigher.toByte())
            writeInt(52, PAGE_ID)
            writeInt(57, AID, Endian.LITTLE)
            writeShort(65, windowEnv.size.toShort(), Endian.LITTLE)
        }

        // 时间戳高位字段以完整 Int 参与校验，序列化时才取低字节
        var checksum = startHigh xor startHigher xor endHigh xor endHigher
        for (field in checksumFields) checksum = checksum xor fields.readUByte(field).toInt()

        val full = ByteArrayIO(payloadFields.size + windowEnv.size + 1).write {
            for (i in payloadFields.indices) writeByte(i, fields.readByte(payloadFields[i]))
            writeByteArray(payloadFields.size, windowEnv)
            writeByte(size - 1, checksum.toByte())
        }

        return rc4Y.encode(full).convert(Encoding.LATIN1)
    }

    private fun resultEncrypt(value: String, table: String): String {
        val remainder = value.length % 3
        val outputSize = value.length / 3 * 4 + if (remainder == 0) 0 else remainder + 1

        return buildString(outputSize) {
            for (base in value.indices step 3) {
                val hasSecond = base + 1 < value.length
                val hasThird = base + 2 < value.length
                val second = if (hasSecond) value[base + 1].code else 0
                val third = if (hasThird) value[base + 2].code else 0
                val bits = (value[base].code shl 16) or (second shl 8) or third
                append(table[(bits ushr 18) and 63])
                append(table[(bits ushr 12) and 63])
                if (hasSecond) append(table[(bits ushr 6) and 63])
                if (hasThird) append(table[bits and 63])
            }
        }
    }
}
