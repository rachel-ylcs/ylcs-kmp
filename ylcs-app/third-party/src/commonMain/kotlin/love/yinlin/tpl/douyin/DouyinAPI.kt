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

    private const val BASE_URL = DouyinUrl.BASE_URL

    private const val RETRY_COUNT = 3
    private const val RETRY_COOLDOWN_STEP = 3000L

    private fun userUrl(secUid: String) = "$BASE_URL/user/$secUid"

    /**
     * 会话 cookie 累积器：在「建会话」这一初始化阶段，
     * 手动串联多个请求的 Set-Cookie，最终打包进 [DouyinCookie]。
     *
     * 只选择性保留访客身份链真正必需的 cookie，其余（广告/AB 等）丢弃。
     */
    private class Session {
        private val map = LinkedHashMap<String, String>()

        // 建会话阶段必须跨请求保留的服务端下发 cookie
        private val keepNames: Set<String> = ["__ac_nonce", "ttwid", "UIFID_TEMP"]

        fun get(name: String): String? = map[name]
        fun set(name: String, value: String) { map[name] = value }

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

    /**
     * GET 预热页（带当前会话 cookie），并把响应的 Set-Cookie 合并回会话。
     *
     * 打的是站点首页：`__ac_nonce` / `ttwid` / `UIFID_TEMP` 都是「加载任意 HTML 页面」的副作用，
     * 与页面属于哪个用户无关，所以这里不需要也不该带 sec_uid。
     */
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

    /**
     * 建立一次访客身份链，得到可复用的 [DouyinCookie]。
     *
     * 返回的 cookie 是**访客身份**，不是「某个用户的 cookie」：
     * - `__ac_nonce` / `__ac_signature`：服务的挑战-应答，证明「我这个客户端过了 JS 校验」
     * - `ttwid` / `UIFID`：访客设备指纹（服务端按 IP + 指纹给的一个匿名身份）
     * - `s_v_web_id` / `msToken`：本地生成的环境指纹与 token
     *
     * 四者都不包含目标用户信息，**一次会话内对所有用户通用**。真正与用户相关的是
     * 接口 query 里的 `sec_user_id` 和 `Referer`，那是 [requestUserDouyin] 的事。
     *
     * 完整初始化链（对齐 douyin_user_posts.py build_session）：
     * ① GET 首页 → 拿 __ac_nonce
     * ② 算 __ac_signature
     * ③ 二次 GET 首页 → 拿 ttwid + UIFID_TEMP，置 UIFID=UIFID_TEMP
     *
     * 抖音对同一出口 IP 有短时频率风控（无 nonce 的挑战页），所以失败时按
     * 3s、6s 递增冷却重试；三次都不成说明确实处于风控窗口，直接抛错。
     */
    suspend fun generateCookie(): DouyinCookie {
        for (attempt in 0 ..< RETRY_COUNT) {
            val session = Session()

            // ① 拿 nonce
            if (warmup(session)) {
                val nonce = session.get("__ac_nonce")
                if (nonce != null) {
                    // ② 算签名（需要有效 nonce）
                    val acSignature = DouyinEncoder.buildAcSignature(nonce)
                    session.set("__ac_signature", acSignature)

                    // ③ 二次预热拿 ttwid / UIFID_TEMP
                    if (warmup(session)) {
                        val ttwid = session.get("ttwid")
                        val uifidTemp = session.get("UIFID_TEMP")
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

            if (attempt + 1 < RETRY_COUNT) delay(RETRY_COOLDOWN_STEP * (attempt + 1))
        }
        error("多次重试仍未建立有效访客身份，可能处于风控窗口")
    }

    /**
     * 用 [generateCookie] 打包好的凭证，主动设置后请求作品列表。
     */
    suspend fun requestUserDouyin(id: String, cookie: DouyinCookie): List<Douyin>? = NetClient.Common.request({
        url = DouyinEncoder.buildUrl(id, cookie)
        headers = [
            HttpHeaders.UserAgent to DouyinEncoder.USER_AGENT,
            HttpHeaders.Referrer to userUrl(id),
            "x-tt-argus" to "1",
        ]
        cookies = cookie.asCookies
    }) { json: JsonObject ->
        val awemeList = json.arr("aweme_list")
        val items: MutableList<Douyin> = []
        for (item in awemeList) items += Fetcher.extractDouyin(item.Object)
        items
    }
}
