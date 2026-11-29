package love.yinlin.tpl.douyin

import androidx.compose.runtime.Stable
import io.ktor.http.encodeURLParameter
import io.ktor.http.formUrlEncode
import love.yinlin.concurrent.Mutex
import love.yinlin.extension.DateEx

@Stable
object DouyinEncoder {
    /** UA 与签名指纹绑定，必须与请求头里的 `User-Agent` 保持一致。 */
    const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    private val acrawlerMutex = Mutex()
    private var acrawlerCache: Acrawler? = null

    suspend fun buildAcSignature(nonce: String): String = acrawlerMutex.with {
        val signer = acrawlerCache ?: Acrawler.create(USER_AGENT).also { acrawlerCache = it }
        signer.init(99999999, 0)
        signer.sign("", nonce)
    }

    internal suspend fun buildAcSignature(nonce: String, clock: () -> Long, random: () -> Double): String {
        val signer = Acrawler.create(USER_AGENT, clock, random)
        signer.init(99999999, 0)
        return signer.sign("", nonce)
    }

    /**
     * 计算 `a_bogus` 查询参数签名
     *
     * @param query 完整 query string（不含 a_bogus 本身）
     */
    fun aBogus(query: String): String = ABogus.sign(query, USER_AGENT)

    internal fun aBogus(query: String, random: () -> Double, clock: () -> Long): String = ABogus.sign(query, USER_AGENT, random, clock)

    private const val BASE36_DIGITS = "0123456789abcdefghijklmnopqrstuvwxyz"
    private const val FINGERPRINT_ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
    private const val GUEST_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+-"

    /** `s_v_web_id`（即 query 里的 fp / verifyFp）。 */
    fun buildFingerprint(): String {
        val base36 = buildString {
            var current = DateEx.CurrentLong
            while (current > 0) {
                append(BASE36_DIGITS[(current % 36).toInt()])
                current /= 36
            }
            reverse()
        }

        val chars = CharArray(36) { FINGERPRINT_ALPHABET.random() }
        for (index in [8, 13, 18, 23]) chars[index] = '_'
        chars[14] = '4'
        val oldIndex = FINGERPRINT_ALPHABET.indexOf(chars[19])
        chars[19] = FINGERPRINT_ALPHABET[(oldIndex and 3) or 8]
        return "verify_${base36}_${chars.concatToString()}"
    }

    /** `msToken`：128 位访客 token，末两位固定 `==` */
    fun buildMsToken(): String {
        val arr = CharArray(128) { GUEST_ALPHABET.random() }
        arr[126] = '='
        arr[127] = '='
        return arr.concatToString()
    }

    private fun queryParams(id: String, cookie: DouyinCookie): List<Pair<String, String>> = [
        "device_platform" to "webapp",
        "aid" to "6383",
        "channel" to "channel_pc_web",
        "pc_client_type" to "1",
        "update_version_code" to "170400",
        "version_code" to "170400",
        "version_name" to "17.4.0",
        "cookie_enabled" to "true",
        "screen_width" to "1536",
        "screen_height" to "864",
        "browser_language" to "zh-CN",
        "browser_platform" to "Win32",
        "browser_name" to "Chrome",
        "browser_version" to "120.0.0.0",
        "browser_online" to "true",
        "engine_name" to "Blink",
        "engine_version" to "120.0.0.0",
        "os_name" to "Windows",
        "os_version" to "10",
        "cpu_core_num" to "8",
        "device_memory" to "8",
        "platform" to "PC",
        "support_h265" to "1",
        "support_dash" to "1",
        "sec_user_id" to id,
        "max_cursor" to "0",
        "count" to "18",
        "locate_query" to "false",
        "show_live_replay_strategy" to "1",
        "need_time_list" to "1",
        "time_list_query" to "0",
        "whale_cut_token" to "",
        "cut_version" to "1",
        "publish_video_strategy_type" to "2",
        "verifyFp" to cookie.fp,
        "fp" to cookie.fp,
        "msToken" to cookie.msToken
    ]

    internal fun buildQuery(id: String, cookie: DouyinCookie): String = queryParams(id, cookie).formUrlEncode()

    fun buildUrl(id: String, cookie: DouyinCookie): String {
        val query = buildQuery(id, cookie)
        return "${DouyinUrl.POST_URL}?${query}&a_bogus=${aBogus(query).encodeURLParameter()}"
    }
}
