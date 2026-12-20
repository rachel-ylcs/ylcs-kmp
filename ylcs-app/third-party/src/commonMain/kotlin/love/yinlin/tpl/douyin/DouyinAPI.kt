package love.yinlin.tpl.douyin

import androidx.compose.runtime.Stable
import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import love.yinlin.data.douyin.*
import love.yinlin.exception.catching
import love.yinlin.exception.catchingNull
import love.yinlin.foundation.NetClient
import love.yinlin.foundation.http.NetCookie
import love.yinlin.foundation.http.NetHeader
import love.yinlin.lang.then
import love.yinlin.serialization.ArrayEmpty
import love.yinlin.serialization.BooleanNull
import love.yinlin.serialization.IntNull
import love.yinlin.serialization.Long
import love.yinlin.serialization.LongNull
import love.yinlin.serialization.Object
import love.yinlin.serialization.ObjectNull
import love.yinlin.serialization.String
import love.yinlin.serialization.StringNull
import love.yinlin.serialization.arr
import love.yinlin.serialization.obj
import love.yinlin.time.toLocalDateTime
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
            val avatar = if (thumbAvatar.isEmpty()) "" else thumbAvatar.replace("100x100", "720x720")
            return DouyinUserInfo(
                id = userId,
                uid = uid,
                name = userName,
                avatar = avatar
            )
        }

        private fun convertInteger(value: Long?): String = when (val actualValue = value ?: 0L) {
            in 0 .. 9999 -> actualValue.toString()
            in 1000 .. Long.MAX_VALUE -> {
                val intPart = actualValue / 10000L
                val hundredths = (actualValue % 10000L) / 100L
                if (hundredths == 0L) "${intPart}万"
                else {
                    val tens = hundredths / 10L
                    val ones = hundredths % 10L
                    val frac = if (ones == 0L) "$tens" else "$tens$ones"
                    "$intPart.${frac}万"
                }
            }
            else -> "0"
        }

        fun extractDouyinUser(user: JsonObject): DouyinUser {
            val cover = user["cover_and_head_image_info"].ObjectNull
                ?.get("profile_cover_list").ArrayEmpty
                .firstOrNull().ObjectNull
                ?.get("cover_url").ObjectNull
                ?.get("url_list").ArrayEmpty
                .firstOrNull().StringNull ?: ""

            return DouyinUser(
                user = extractUserInfo(user),
                background = cover,
                location = user["ip_location"].StringNull?.removePrefix("IP属地：") ?: "IP未知",
                signature = user["signature"].StringNull?.replace('\n', ' ') ?: "",
                douyinNum = convertInteger(user["aweme_count"].LongNull),
                followNum = convertInteger(user["following_count"].LongNull),
                fansNum = convertInteger(user["follower_count"].LongNull),
                likeNum = convertInteger(user["total_favorited"].LongNull),
            )
        }

        fun extractMedias(aweme: JsonObject): List<DouyinMedia> {
            val medias: MutableList<DouyinMedia> = []

            val pics = aweme["images"].ArrayEmpty
            if (pics.isNotEmpty()) { // 图文
                for (picItem in pics) {
                    val pic = picItem.Object
                    val url = pic.arr("url_list").firstOrNull().StringNull ?: continue
                    medias += DouyinMedia.Image(url, url)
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

        fun extractDouyinComment(comment: JsonObject): DouyinComment = DouyinComment(
            id = comment["cid"].String,
            user = extractUserInfo(comment.obj("user")),
            time = ((comment["create_time"].LongNull ?: 0) * 1000).toLocalDateTime!!,
            location = comment["ip_label"]?.StringNull ?: "IP未知",
            content = comment["text"].StringNull ?: "",
            medias = comment["image_list"].ArrayEmpty.map {
                val image = it.Object
                DouyinMedia.Image(
                    image = image.obj("thumb_url").arr("url_list").first().String,
                    source = image.obj("origin_url").arr("url_list").first().String
                )
            },
            data = DouyinData(
                recommendNum = 0,
                commentNum = comment["reply_comment_total"].IntNull ?: comment["comment_reply_total"].IntNull ?: 0,
                likeNum = comment["digg_count"].IntNull ?: 0,
                admireNum = 0,
                repostNum = 0,
                collectNum = 0,
            ),
            replyToId = comment["reply_to_reply_id"]?.StringNull,
        )
    }

    // ######## 相关API ########

    const val COMMENT_PAGE_SIZE: Int = 20

    private const val RETRY_COUNT = 3
    private const val RETRY_COOLDOWN_STEP = 3000L

    private class Session {
        private val map = LinkedHashMap<String, String>()
        private val keepNames: Set<String> = ["__ac_nonce", "ttwid", "UIFID_TEMP"]

        var webid: String = ""

        operator fun get(name: String): String? = map[name]
        operator fun set(name: String, value: String) { map[name] = value }

        fun merge(respCookies: NetCookie, respHeaders: NetHeader) {
            for ([name, cookie] in respCookies) {
                if (name !in keepNames) continue
                if (!cookie.value.equals("deleted", ignoreCase = true)) map[name] = cookie.value
            }
            webid = DouyinCookie.captureWebID(respHeaders) ?: return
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
        session.merge(cookies, headers)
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
                                acSignature = acSignature,
                                webid = session.webid,
                            )
                        }
                    }
                }
            }

            if (attempt + 1 < RETRY_COUNT) delay((RETRY_COOLDOWN_STEP * (attempt + 1)).milliseconds)
        }
        null
    }

    private fun requestHeaders(referer: String): NetHeader = NetHeader(
        HttpHeaders.UserAgent to DouyinEncoder.USER_AGENT,
        HttpHeaders.Accept to "application/json, text/plain, */*",
        HttpHeaders.Referrer to referer,
        "x-tt-argus" to "1",
    )

    suspend fun requestUserDouyin(id: String, cookie: DouyinCookie): List<Douyin>? = NetClient.Common.request<JsonObject, List<Douyin>>({
        url = DouyinEncoder.buildUrl(DouyinUrl.POST_URL, DouyinParameters([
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
        ]) + DouyinParameters.Common + cookie.asParameters)
        headers = requestHeaders(DouyinUrl.userUrl(id))
        cookies = cookie.asCookies
    }) {
        DouyinCookie.captureWebID(headers)?.then { cookie.webid = it }

        val awemeList = body.arr("aweme_list")
        val items: MutableList<Douyin> = []
        for (item in awemeList) {
            catching {
                items += Fetcher.extractDouyin(item.Object)
            }
        }
        items
    }

    suspend fun requestUser(id: String, cookie: DouyinCookie): DouyinUser? = NetClient.Common.request<JsonObject, DouyinUser>({
        url = DouyinEncoder.buildUrl(DouyinUrl.PROFILE_URL, DouyinParameters([
            "sec_user_id" to id,
            "publish_video_strategy_type" to "2",
            "source" to "channel_pc_web",
            "personal_center_strategy" to "1",
        ]) + DouyinParameters.Common + cookie.asParameters)
        headers = requestHeaders(DouyinUrl.userUrl(id))
        cookies = cookie.asCookies
    }) {
        DouyinCookie.captureWebID(headers)?.then { cookie.webid = it }

        Fetcher.extractDouyinUser(body.obj("user"))
    }

    suspend fun requestComments(awemeId: String, cookie: DouyinCookie, cursor: Int = 0, count: Int = COMMENT_PAGE_SIZE): DouyinCommentPage? = NetClient.Common.request<JsonObject, DouyinCommentPage>({
        url = DouyinEncoder.buildUrl(DouyinUrl.COMMENT_URL, DouyinParameters([
            "aweme_id" to awemeId,
            "cursor" to cursor.toString(),
            "count" to count.toString(),
            "item_type" to "0",
            "whale_cut_token" to "",
            "cut_version" to "1",
            "rcFT" to "",
        ]) + DouyinParameters.Common + cookie.asParameters)
        headers = requestHeaders(DouyinUrl.videoUrl(awemeId))
        cookies = cookie.asCookies
    }) {
        DouyinCookie.captureWebID(headers)?.then { cookie.webid = it }

        val resultBody = body
        val hasMore = resultBody["has_more"]

        val items: MutableList<DouyinComment> = []
        for (item in resultBody.arr("comments")) {
            catching {
                items += Fetcher.extractDouyinComment(item.Object)
            }
        }

        DouyinCommentPage(
            cursor = resultBody["cursor"].IntNull ?: (cursor + items.size),
            hasMore = hasMore.BooleanNull ?: ((hasMore.IntNull ?: 0) != 0),
            items = items
        )
    }
}
