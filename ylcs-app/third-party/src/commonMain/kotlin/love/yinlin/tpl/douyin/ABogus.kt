package love.yinlin.tpl.douyin

import love.yinlin.encoding.Encoding
import love.yinlin.encoding.convert
import love.yinlin.extension.DateEx
import love.yinlin.foundation.cryptography.RC4
import love.yinlin.foundation.cryptography.SM3
import kotlin.math.ceil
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

    private val sm3 = SM3()
    // RC4 密钥：UA 摘要用 [0,1,14]，最终混淆用 "y"
    private val rc4Ua = RC4([0, 1, 14])
    private val rc4Y = RC4(['y'.code.toByte()])

    /**
     * 计算 `a_bogus`。
     * @param query 完整 query string（不含 a_bogus 本身）
     * @param userAgent 必须与请求头里的 User-Agent 一致，否则 UA 摘要对不上
     */
    fun sign(query: String, userAgent: String): String = sign(query, userAgent, { Random.nextDouble() }, { DateEx.CurrentLong })

    /**
     * 冻结变异体：注入固定的时间与随机源，用于与 Python 参考实现逐字节对拍
     */
    internal fun sign(query: String, userAgent: String, random: () -> Double, clock: () -> Long): String {
        // 前缀 12 个字符由随机数决定（4 字节 × 3 组）
        var result = randomStr(random() * 10000, random() * 10000, random() * 10000)
        result += rc4BbStr(query, userAgent, WINDOW_ENV, clock)
        return resultEncrypt(result, S4) + "="
    }

    private fun randomStr(r1: Double, r2: Double, r3: Double): String = buildString {
        append(genRandom(r1.toInt(), [3, 45]))
        append(genRandom(r2.toInt(), [1, 0]))
        append(genRandom(r3.toInt(), [1, 5]))
    }

    private fun genRandom(r: Int, option: IntArray): String {
        val a = (r and 255 and 170) or (option[0] and 85)
        val b = (r and 255 and 85) or (option[0] and 170)
        val c = ((r shr 8) and 255 and 170) or (option[1] and 85)
        val d = ((r shr 8) and 255 and 85) or (option[1] and 170)
        val arr: CharArray = [a.toChar(), b.toChar(), c.toChar(), d.toChar()]
        return arr.concatToString()
    }

    private fun rc4BbStr(urlSearchParams: String, userAgent: String, windowEnvStr: String, clock: () -> Long): String {
        // 时间戳按 64 位保留：b[24]/b[25] 取的是 2^32、2^40 位以上的高字节，
        // 先用 Int 截断会丢掉这些位
        val startTime = clock()
        val endTime = clock()

        val startLow = startTime.toInt()
        val endLow = endTime.toInt()

        val urlSearchParamsList = sm3.encode(sm3.encode((urlSearchParams + "cus").convert()))
        val cus = sm3.encode(sm3.encode("cus".convert()))
        val uaRc4 = rc4Ua.encode(userAgent.convert())
        val ua = sm3.encode(resultEncrypt(uaRc4.convert(Encoding.LATIN1), S3).convert())

        val b = IntArray(73)
        b[8] = 3
        b[16] = startLow
        b[18] = 44
        val args: IntArray = [0, 1, 14]

        b[20] = (b[16] ushr 24) and 255
        b[21] = (b[16] ushr 16) and 255
        b[22] = (b[16] ushr 8) and 255
        b[23] = b[16] and 255
        b[24] = (startTime / 4294967296L).toInt()
        b[25] = (startTime / 1099511627776L).toInt()

        b[26] = (args[0] ushr 24) and 255
        b[27] = (args[0] ushr 16) and 255
        b[28] = (args[0] ushr 8) and 255
        b[29] = args[0] and 255
        b[30] = (args[1] / 256) and 255
        b[31] = args[1] % 256 and 255
        b[32] = (args[1] ushr 24) and 255
        b[33] = (args[1] ushr 16) and 255
        b[34] = (args[2] ushr 24) and 255
        b[35] = (args[2] ushr 16) and 255
        b[36] = (args[2] ushr 8) and 255
        b[37] = args[2] and 255

        b[38] = urlSearchParamsList[21].toInt() and 255
        b[39] = urlSearchParamsList[22].toInt() and 255
        b[40] = cus[21].toInt() and 255
        b[41] = cus[22].toInt() and 255
        b[42] = ua[23].toInt() and 255
        b[43] = ua[24].toInt() and 255

        b[44] = (endLow ushr 24) and 255
        b[45] = (endLow ushr 16) and 255
        b[46] = (endLow ushr 8) and 255
        b[47] = endLow and 255
        b[48] = b[8]
        b[49] = (endTime / 4294967296L).toInt()
        b[50] = (endTime / 1099511627776L).toInt()

        b[51] = PAGE_ID
        b[52] = (PAGE_ID ushr 24) and 255
        b[53] = (PAGE_ID ushr 16) and 255
        b[54] = (PAGE_ID ushr 8) and 255
        b[55] = PAGE_ID and 255
        b[56] = AID
        b[57] = AID and 255
        b[58] = (AID ushr 8) and 255
        b[59] = (AID ushr 16) and 255
        b[60] = (AID ushr 24) and 255

        val windowEnvList = windowEnvStr.convert()
        b[64] = windowEnvList.size
        b[65] = b[64] and 255
        b[66] = (b[64] ushr 8) and 255

        val vals: IntArray = [18, 20, 26, 30, 38, 40, 42, 21, 27, 31, 35, 39, 41, 43, 22, 28, 32, 36, 23, 29, 33, 37, 44, 45, 46, 47, 48, 49, 50, 24, 25, 52, 53, 54, 55, 57, 58, 59, 60, 65, 66, 70, 71]
        var x = 0
        for (v in vals) x = x xor b[v]
        b[72] = x

        val bb: IntArray = [
            b[18], b[20], b[52], b[26], b[30], b[34], b[58], b[38], b[40], b[53], b[42], b[21], b[27], b[54], b[55], b[31],
            b[35], b[57], b[39], b[41], b[43], b[22], b[28], b[32], b[60], b[36], b[23], b[29], b[33], b[37], b[44], b[45],
            b[59], b[46], b[47], b[48], b[49], b[50], b[24], b[25], b[65], b[66], b[70], b[71]
        ]

        val full = ByteArray(bb.size + windowEnvList.size + 1)
        for (i in bb.indices) full[i] = bb[i].toByte()
        for (i in windowEnvList.indices) full[bb.size + i] = windowEnvList[i]
        full[full.size - 1] = b[72].toByte()

        return rc4Y.encode(full).convert(Encoding.LATIN1)
    }

    private fun resultEncrypt(longStr: String, table: String): String = buildString {
        val total = ceil(longStr.length / 3.0 * 4).toInt()
        for (i in 0 ..< total) {
            val base = (i / 4) * 3
            val c0 = if (base < longStr.length) longStr[base].code else 0
            val c1 = if (base + 1 < longStr.length) longStr[base + 1].code else 0
            val c2 = if (base + 2 < longStr.length) longStr[base + 2].code else 0
            val v = (c0 shl 16) or (c1 shl 8) or c2
            val key = i % 4

            append(when (key) {
                0 -> table[(v ushr 18) and 63]
                1 -> table[(v ushr 12) and 63]
                2 -> table[(v ushr 6) and 63]
                else -> table[v and 63]
            })
        }
    }
}
