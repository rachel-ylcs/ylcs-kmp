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

    suspend fun requestUserDouyin(id: String, cookie: DouyinCookie): List<Douyin>? = NetClient.Common.request({
        url = DouyinEncoder.buildUrl(id, cookie)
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
}
