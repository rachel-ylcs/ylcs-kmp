package love.yinlin.tpl.douyin

import androidx.compose.runtime.Stable
import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import love.yinlin.common.TPProxy
import love.yinlin.data.douyin.*
import love.yinlin.extension.*
import love.yinlin.foundation.NetClient
import love.yinlin.foundation.http.NetCookie
import love.yinlin.foundation.http.NetHeader
import kotlin.time.Duration.Companion.milliseconds

@Stable
object DouyinAPI {
    @Stable
    private object Fetcher {
        fun extractUserInfo(user: JsonObject): DouyinUserInfo {
            // 提取名称和头像
            val userId = user["sec_uid"].String
            val uid = user["uid"].String
            val userName = user["nickname"].String
            val thumbAvatar = user.obj("avatar_thumb").arr("url_list").firstOrNull().StringNull ?: ""
            val avatar = if (thumbAvatar.isEmpty()) "" else TPProxy.proxyRes(thumbAvatar.replace("100x100", "720x720"))
            return DouyinUserInfo(
                id = userId,
                uid = uid,
                name = userName,
                avatar = avatar
            )
        }

        fun extractMedias(aweme: JsonObject): List<DouyinMedia> {
            val medias: MutableList<DouyinMedia> = []

            val pics = aweme["images"].ArrayEmpty
            if (pics.isNotEmpty()) { // 图文
                for (picItem in pics) {
                    val pic = picItem.Object
                    val url = pic.arr("url_list").firstOrNull().StringNull ?: continue
                    medias += DouyinMedia.Image(url)
                }
            }
            else if ("video" in aweme) { // 视频
                val video = aweme["video"].Object
                val playAddr = video["play_addr"].ObjectNull ?: video["play_addr_264"].ObjectNull ?: video["play_addr_265"].Object
                val cover = video["cover"].ObjectNull ?: video["raw_cover"].ObjectNull ?: video["origin_cover"].Object
                val videoList = playAddr.arr("url_list").mapNotNull { it.StringNull }
                if (videoList.isNotEmpty()) {
                    medias += DouyinMedia.Video(
                        image = cover.arr("url_list").firstOrNull().StringNull ?: "",
                        // 视频一般底部有效
                        videoList = videoList.reversed()
                    )
                }
            }

            return medias
        }

        fun extractDouyin(aweme: JsonObject): Douyin {
            // 提取ID
            val awemeId = aweme["aweme_id"].String
            val userInfo = extractUserInfo(aweme.obj("author"))
            // 提取时间
            val time = (aweme["create_time"].Long * 1000).toLocalDateTime!!
            // 提取IP
            val location = aweme["region"]?.StringNull ?: "IP未知"
            // 提取标题和内容
            val title = (aweme["preview_title"] ?: aweme["caption"]).StringNull ?: ""
            val content = aweme["desc"].StringNull ?: ""
            // 提取数据
            val statistics = aweme.obj("statistics")
            val data = DouyinData(
                recommendNum = statistics["recommend_count"].IntNull ?: 0,
                commentNum = statistics["comment_count"].IntNull ?: 0,
                likeNum = statistics["digg_count"].IntNull ?: 0,
                admireNum = statistics["admire_count"].IntNull ?: 0,
                repostNum = statistics["share_count"].IntNull ?: 0,
                collectNum = statistics["collect_count"].IntNull ?: 0
            )
            return Douyin(
                id = awemeId,
                user = userInfo,
                time = time,
                location = location,
                title = title,
                content = content,
                data = data,
                medias = extractMedias(aweme)
            )
        }
    }

    // ######## 相关API ########

    private const val RETRY_COUNT = 2
    private const val RETRY_COOLDOWN_STEP = 3000L

    private class Session {
        private val map = LinkedHashMap<String, String>()
        private val keepNames: Set<String> = ["__ac_nonce", "ttwid", "UIFID_TEMP"]

        operator fun get(name: String): String? = map[name]
        operator fun set(name: String, value: String) { map[name] = value }

        fun merge(respCookies: NetCookie) {
            for ([name, cookie] in respCookies) {
                if (name !in keepNames) continue
                if (!cookie.value.equals("deleted", ignoreCase = true)) map[name] = cookie.value
            }
        }

        fun asNetCookie(): NetCookie? = if (map.isEmpty()) null else NetCookie(map.map { [k, v] ->
            Cookie(k, v, encoding = CookieEncoding.RAW)
        })
    }

    private suspend fun warmup(session: Session): Boolean = NetClient.Common.request<ByteArray, Unit>({
        url = DouyinUrl.BASE_URL
        headers = [
            HttpHeaders.UserAgent to DouyinEncoder.USER_AGENT,
            HttpHeaders.Accept to NetHeader.AcceptAll,
            HttpHeaders.AcceptLanguage to NetHeader.AcceptLanguageDefault
        ]
        cookies = session.asNetCookie()
    }) {
        session.merge(cookies)
    } != null

    suspend fun generateCookie(): DouyinCookie? = catchingNull {
        for (attempt in 0 ..< RETRY_COUNT) {
            val session = Session()

            // nonce
            if (warmup(session)) {
                val nonce = session["__ac_nonce"]
                if (nonce != null) {
                    // acSignature
                    val acSignature = DouyinEncoder.buildAcSignature(nonce)
                    session["__ac_signature"] = acSignature

                    // ttwid / UIFID_TEMP
                    if (warmup(session)) {
                        val ttwid = session["ttwid"]
                        val uifidTemp = session["UIFID_TEMP"]
                        if (ttwid != null && uifidTemp != null) {
                            return DouyinCookie(
                                ttwid = ttwid,
                                fp = DouyinEncoder.buildFingerprint(),
                                msToken = DouyinEncoder.buildMsToken(),
                                uifid = uifidTemp,
                                acNonce = nonce,
                                acSignature = acSignature
                            )
                        }
                    }
                }
            }

            if (attempt + 1 < RETRY_COUNT) delay((RETRY_COOLDOWN_STEP * (attempt + 1)).milliseconds)
        }
        null
    }

    private fun userDouyinParameters(id: String, cookie: DouyinCookie): List<Pair<String, String>> = [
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

    suspend fun requestUserDouyin(id: String, cookie: DouyinCookie): List<Douyin>? = NetClient.Common.request({
        url = DouyinEncoder.buildUrl(userDouyinParameters(id, cookie))
        headers = [
            HttpHeaders.UserAgent to DouyinEncoder.USER_AGENT,
            HttpHeaders.Referrer to DouyinUrl.userUrl(id),
            "x-tt-argus" to "1",
        ]
        cookies = cookie.asCookies
    }) { json: JsonObject ->
        val awemeList = json.arr("aweme_list")
        val items: MutableList<Douyin> = []
        for (item in awemeList) {
            catching {
                items += Fetcher.extractDouyin(item.Object)
            }
        }
        items
    }

    suspend fun requestDouyinDetails(id: String, cookie: DouyinCookie) = NetClient.Common.request({

    }) { json: JsonObject ->
        json
    }
}
