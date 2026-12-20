package love.yinlin.tpl.bilibili

import androidx.compose.runtime.Stable
import io.ktor.http.HttpHeaders
import io.ktor.http.fromHttpToGmtDate
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import love.yinlin.data.bilibili.*
import love.yinlin.exception.catchingNull
import love.yinlin.foundation.NetClient
import love.yinlin.foundation.http.NetHeader
import love.yinlin.serialization.ArrayEmpty
import love.yinlin.serialization.Boolean
import love.yinlin.serialization.BooleanNull
import love.yinlin.serialization.Int
import love.yinlin.serialization.IntNull
import love.yinlin.serialization.LongNull
import love.yinlin.serialization.Object
import love.yinlin.serialization.ObjectNull
import love.yinlin.serialization.String
import love.yinlin.serialization.StringNull
import love.yinlin.serialization.arr
import love.yinlin.serialization.obj
import love.yinlin.serialization.toJsonString
import love.yinlin.time.Clock
import love.yinlin.time.toLocalDateTime
import kotlin.time.Duration.Companion.milliseconds

@Stable
object BilibiliAPI {
    @Stable
    object Fetcher {
        fun extractUser(json: JsonObject, followNum: Int = 0, fansNum: Int = 0): BilibiliUser {
            val data = json.obj("data")
            val user = BilibiliUserInfo(
                id = data["mid"].String,
                name = data["name"].String,
                avatar = data["face"].String
            )
            return BilibiliUser(
                user = user,
                sex = data["sex"].String,
                birthday = data["birthday"].String,
                signature = data["sign"].String,
                level = data["level"].Int,
                followNum = followNum,
                fansNum = fansNum,
                official = data.obj("official").let { official ->
                    val type = official["type"].Int
                    val title = official["title"].String
                    val desc = official["desc"].String
                    if (type != -1 && title.isNotEmpty() && desc.isNotEmpty()) {
                        BilibiliOfficial(title, desc)
                    } else null
                },
                vipTitle = data.obj("vip").let { vip ->
                    val status = vip["status"].Int
                    val label = vip.obj("label")["text"].String
                    label.takeIf { status != 0 && it.isNotEmpty() }
                },
                // top_photo 为空时接口只返回域名，不能直接拼接
                background = data["top_photo"].String.takeIf { it.isNotEmpty() }?.let { "https://i0.hdslb.com/$it" } ?: "",
                liveRoom = data["live_room"].ObjectNull?.let { liveRoom ->
                    BilibiliLiveRoom(
                        id = liveRoom["roomid"].String,
                        url = liveRoom["url"].String,
                        title = liveRoom["title"].String,
                        cover = liveRoom["cover"].String,
                        live = liveRoom["liveStatus"].Int != 0,
                    )
                },
                school = data["school"].ObjectNull?.get("name")?.String,
                tags = data["tags"].ArrayEmpty.map { it.String },
                charging = data.obj("elec").obj("show_info")["list"].ArrayEmpty.map {
                    val payUser = it.Object
                    BilibiliUserInfo(
                        id = payUser["pay_mid"].String,
                        name = payUser["uname"].String,
                        avatar = payUser["avatar"].String
                    )
                }
            )
        }

        // 评论区定位：动态本身不承载评论，需要 basic 中的 comment_id_str / comment_type
        private fun extractTarget(json: JsonObject): BilibiliCommentTarget {
            val basic = json["basic"]?.ObjectNull
            return BilibiliCommentTarget(
                oid = basic?.get("comment_id_str")?.StringNull ?: json["id_str"].String,
                type = basic?.get("comment_type")?.IntNull ?: 17
            )
        }

        private fun extractDynamicMedias(opus: JsonObject, pictures: List<BilibiliRichNode.Picture>): List<BilibiliMedia> = buildList {
            for (pic in opus.arr("pics")) {
                add(BilibiliMedia.Image(image = pic.Object["url"].String))
            }
            for (picture in pictures) {
                for (url in picture.urlList) {
                    add(BilibiliMedia.Image(image = url))
                }
            }
        }

        // 文字 / 图文 / 专栏
        private fun extractDynamicOpus(json: JsonObject, raw: BilibiliDynamic): Bilibili {
            val opus = json.obj("major").obj("opus")
            val [richText, pictures] = BilibiliRichNode.parse(opus.obj("summary").arr("rich_text_nodes"))

            return Bilibili.Draw(
                raw = raw,
                title = opus["title"].String,
                content = richText.toJsonString(),
                medias = extractDynamicMedias(opus, pictures)
            )
        }

        // 视频
        private fun extractDynamicAV(json: JsonObject, raw: BilibiliDynamic): Bilibili {
            val archive = json.obj("major").obj("archive")
            val stat = archive.obj("stat")

            return Bilibili.Video(
                raw = raw,
                title = archive["title"].String,
                content = archive["desc"].String,
                medias = [
                    BilibiliMedia.Video(image = archive["cover"].String, aid = archive["aid"].String, bvid = archive["bvid"].String)
                ],
                danmakuNum = stat["danmaku"].String,
                playNum = stat["play"].String,
            )
        }

        // 转发
        private fun extractDynamicForward(json: JsonObject, raw: BilibiliDynamic): Bilibili {
            val [richText, pictures] = BilibiliRichNode.parse(json.obj("desc").arr("rich_text_nodes"))
            val medias = buildList {
                for (picture in pictures) {
                    for (url in picture.urlList) {
                        add(BilibiliMedia.Image(image = url))
                    }
                }
            }

            return Bilibili.Video(
                raw = raw,
                title = "【转发动态】",
                content = richText.toJsonString(),
                medias = medias,
                danmakuNum = "0",
                playNum = "0"
            )
        }

        fun extractDynamic(json: JsonObject): Bilibili {
            val modules = json.obj("modules")
            val author = modules.obj("module_author")
            val stat = modules.obj("module_stat")
            val dynamic = modules.obj("module_dynamic")

            val bilibili = BilibiliDynamic(
                id = json["id_str"].String,
                user = BilibiliUserInfo(
                    id = author["mid"].String,
                    name = author["name"].String,
                    avatar = author["face"].String
                ),
                time = (author["pub_ts"].String.toLong() * 1000).toLocalDateTime!!,
                location = author["pub_location_text"].String,
                target = extractTarget(json),
                data = BilibiliData(
                    commentNum = stat.obj("comment")["count"].Int,
                    likeNum = stat.obj("like")["count"].Int,
                    repostNum = stat.obj("forward")["count"].Int
                )
            )

            // https://github.com/Mr-KingLong/bilibili-API-collect/blob/master/docs/dynamic/dynamic_enum.md
            return when (json["type"].String) {
                "DYNAMIC_TYPE_WORD" -> extractDynamicOpus(dynamic, bilibili)
                "DYNAMIC_TYPE_DRAW" -> extractDynamicOpus(dynamic, bilibili)
                "DYNAMIC_TYPE_AV" -> extractDynamicAV(dynamic, bilibili)
                "DYNAMIC_TYPE_ARTICLE" -> extractDynamicOpus(dynamic, bilibili)
                "DYNAMIC_TYPE_LIVE" -> error("直播分享")
                "DYNAMIC_TYPE_LIVE_RCMD" -> error("直播")
                "DYNAMIC_TYPE_COMMON_SQUARE" -> error("装扮")
                "DYNAMIC_TYPE_UGC_SEASON" -> error("合集")
                "DYNAMIC_TYPE_COURSES_SEASON" -> error("课程")
                "DYNAMIC_TYPE_MEDIALIST" -> error("收藏")
                "DYNAMIC_TYPE_FORWARD" -> extractDynamicForward(dynamic, bilibili)
                else -> error("暂不支持的动态")
            }
        }

        fun extractUserDynamic(json: JsonObject): BilibiliPage {
            val data = json.obj("data")
            val hasMore = data["has_more"].Boolean
            val offset = data["offset"].String
            val arr = data["items"].ArrayEmpty
            val items: MutableList<Bilibili> = []
            for (item in arr) {
                catchingNull { extractDynamic(item.Object) }?.let { items += it }
            }
            val actualOffset = offset.takeIf { hasMore && it.isNotEmpty() }
            return BilibiliPage(cursor = actualOffset, items = items)
        }

        // 投稿列表（arc/search）
        // 列表里没有作者头像，作者信息由调用方从用户详情带入
        fun extractVideo(video: JsonObject, user: BilibiliUserInfo): Bilibili {
            val aid = video["aid"].String
            val bvid = video["bvid"].String
            return Bilibili.Video(
                id = bvid,
                user = user,
                time = ((video["created"].LongNull ?: 0L) * 1000).toLocalDateTime!!,
                location = "IP未知",
                target = BilibiliCommentTarget(oid = aid, type = 1),
                title = video["title"].String,
                content = video["description"].StringNull ?: "",
                data = BilibiliData(
                    commentNum = video["comment"].IntNull ?: 0,
                    likeNum = 0,
                    repostNum = 0,
                    danmakuNum = video["video_review"].StringNull,
                    playNum = video["play"].StringNull,
                ),
                medias = [BilibiliMedia.Video(image = video["pic"].String, aid = aid, bvid = bvid)]
            )
        }

        // 视频详情（web-interface/view）
        fun extractVideoDetails(data: JsonObject): Bilibili {
            val aid = data["aid"].String
            val bvid = data["bvid"].String
            val owner = data.obj("owner")
            val stat = data.obj("stat")
            return Bilibili.Video(
                id = bvid,
                user = BilibiliUserInfo(
                    id = owner["mid"].String,
                    name = owner["name"].String,
                    avatar = owner["face"].String
                ),
                time = ((data["pubdate"].LongNull ?: 0L) * 1000).toLocalDateTime!!,
                location = "IP未知",
                target = BilibiliCommentTarget(oid = aid, type = 1),
                title = data["title"].String,
                content = data["desc"].StringNull ?: "",
                data = BilibiliData(
                    commentNum = stat["reply"].IntNull ?: 0,
                    likeNum = stat["like"].IntNull ?: 0,
                    repostNum = stat["share"].IntNull ?: 0,
                    danmakuNum = stat["danmaku"].StringNull,
                    playNum = stat["view"].StringNull,
                ),
                medias = [BilibiliMedia.Video(image = data["pic"].String, aid = aid, bvid = bvid)]
            )
        }

        private fun extractCommentContent(json: JsonObject): String = json["content"]?.ObjectNull?.get("message")?.StringNull ?: ""

        private fun extractCommentLocation(json: JsonObject): String =
            json["reply_control"]?.ObjectNull?.get("location")?.StringNull?.removePrefix("IP属地：") ?: "IP未知"

        private fun extractCommentId(json: JsonObject): String =
            json["rpid_str"]?.StringNull ?: json["rpid"].String

        private fun extractCommentUser(json: JsonObject): BilibiliUserInfo {
            val member = json.obj("member")
            return BilibiliUserInfo(
                id = member["mid"].String,
                name = member["uname"].String,
                avatar = member["avatar"].String
            )
        }

        fun extractSubComment(json: JsonObject): BilibiliSubComment {
            val root = json["root_str"]?.StringNull
            val parent = json["parent_str"]?.StringNull
            return BilibiliSubComment(
                id = extractCommentId(json),
                user = extractCommentUser(json),
                time = ((json["ctime"].LongNull ?: 0L) * 1000).toLocalDateTime!!,
                location = extractCommentLocation(json),
                content = extractCommentContent(json),
                replyToId = parent?.takeIf { it != root }
            )
        }

        fun extractComment(json: JsonObject): BilibiliComment {
            val medias = json["content"]?.ObjectNull?.get("pictures").ArrayEmpty.map {
                BilibiliMedia.Image(image = it.Object["img_src"].String)
            }
            val subComments: MutableList<BilibiliSubComment> = []
            for (item in json["replies"].ArrayEmpty) {
                catchingNull { extractSubComment(item.Object) }?.let { subComments += it }
            }

            return BilibiliComment(
                id = extractCommentId(json),
                user = extractCommentUser(json),
                time = ((json["ctime"].LongNull ?: 0L) * 1000).toLocalDateTime!!,
                location = extractCommentLocation(json),
                content = extractCommentContent(json),
                medias = medias,
                data = BilibiliData(
                    commentNum = json["rcount"].IntNull ?: 0,
                    likeNum = json["like"].IntNull ?: 0,
                    repostNum = 0
                ),
                subComments = subComments
            )
        }

        fun extractCommentPage(json: JsonObject): Pair<List<BilibiliComment>, Int?> {
            val data = json.obj("data")
            val cursor = data["cursor"]?.ObjectNull
            val items: MutableList<BilibiliComment> = []
            // 置顶评论与普通评论可能重复
            val seen: MutableSet<String> = []
            for (reply in data["top_replies"].ArrayEmpty) {
                catchingNull { extractComment(reply.Object) }?.let { if (seen.add(it.id)) items += it }
            }
            for (reply in data["replies"].ArrayEmpty) {
                catchingNull { extractComment(reply.Object) }?.let { if (seen.add(it.id)) items += it }
            }
            val next = if (cursor?.get("is_end")?.BooleanNull == true) null else cursor?.get("next")?.IntNull
            return items to next
        }

        fun extractSearchUser(json: JsonObject): BilibiliUserInfo = BilibiliUserInfo(
            id = json["mid"].String,
            name = json["uname"].String,
            // 搜索接口返回的是协议相对地址
            avatar = json["upic"].String.let { if (it.startsWith("//")) "https:$it" else it }
        )
    }

    // ######## 相关API ########

    private const val RETRY_COUNT = 6
    private const val RETRY_INTERVAL = 500L

    const val PAGE_SIZE = 20 // 搜索与评论每页数量
    const val VIDEO_PAGE_SIZE = 30 // 投稿列表每页数量

    private const val VISITOR_TTL = 10 * 60 * 1000L

    private var visitor: BilibiliVisitor? = null
    private var visitorExpireAt: Long = 0L

    fun invalidateVisitor() {
        visitor = null
        visitorExpireAt = 0L
    }

    private suspend fun <T : Any> retry(isValid: (T) -> Boolean = { true }, block: suspend () -> T?): T? {
        var fallback: T? = null
        for (attempt in 0 ..< RETRY_COUNT) {
            val result = block()
            if (result != null) {
                if (isValid(result)) return result
                fallback = result
            }
            if (attempt + 1 < RETRY_COUNT) delay((RETRY_INTERVAL * (attempt + 1)).milliseconds)
        }
        return fallback
    }

    private fun JsonObject.requireOk(): JsonObject {
        val code = this["code"].IntNull ?: -1
        if (code != 0) error("bilibili code $code")
        return this
    }

    private suspend fun generateVisitor(): BilibiliVisitor? {
        val cached = visitor
        if (cached != null && Clock.CurrentLong < visitorExpireAt) return cached

        return NetClient.Common.request<JsonObject, BilibiliVisitor>({
            url = BilibiliUrl.NAV
            headers = [HttpHeaders.UserAgent to BilibiliEncoder.USER_AGENT]
        }) {
            val wbi = body.obj("data").obj("wbi_img")
            val imgKey = wbi["img_url"].String.substringBefore('?').substringAfterLast('/').substringBeforeLast('.')
            val subKey = wbi["sub_url"].String.substringBefore('?').substringAfterLast('/').substringBeforeLast('.')
            // 本地时钟可能不准，用响应头 Date 校正
            val serverTime = headers[HttpHeaders.Date]?.fromHttpToGmtDate()?.timestamp ?: Clock.CurrentLong
            BilibiliVisitor(imgKey, subKey, serverTime - Clock.CurrentLong).also {
                visitor = it
                visitorExpireAt = Clock.CurrentLong + VISITOR_TTL
            }
        }
    }

    private fun spaceHeaders(uid: String, section: String = ""): NetHeader = [
        HttpHeaders.UserAgent to BilibiliEncoder.USER_AGENT,
        HttpHeaders.Referrer to (BilibiliUrl.userUrl(uid) + section),
        HttpHeaders.Origin to BilibiliUrl.SPACE,
        HttpHeaders.Accept to BilibiliEncoder.ACCEPT_JSON
    ]

    private fun commentHeaders(target: BilibiliCommentTarget): NetHeader = [
        HttpHeaders.UserAgent to BilibiliEncoder.USER_AGENT,
        HttpHeaders.Referrer to (if (target.type == 1) BilibiliUrl.videoUrl(target.oid) else BilibiliUrl.LANDPAGE),
        HttpHeaders.Origin to BilibiliUrl.ORIGIN,
        HttpHeaders.Accept to "application/json, text/plain, */*"
    ]

    suspend fun generateCookie(): BilibiliCookie? {
        val bnut = NetClient.Common.request<ByteArray, String>({
            url = BilibiliUrl.LANDPAGE
            headers = [HttpHeaders.UserAgent to BilibiliEncoder.USER_AGENT]
        }) {
            cookies["b_nut"]?.value ?: ""
        }

        val [buvid3, buvid4] = NetClient.Common.request<JsonObject, Pair<String, String>>({
            url = BilibiliUrl.FINGER
            headers = [
                HttpHeaders.UserAgent to BilibiliEncoder.USER_AGENT,
                HttpHeaders.Referrer to BilibiliUrl.LANDPAGE
            ]
        }) {
            val data = body.obj("data")
            data["b_3"].String to data["b_4"].String
        } ?: return null

        return BilibiliCookie(buvid3 = buvid3, buvid4 = buvid4, bnut = bnut ?: "")
    }

    suspend fun requestUserStat(uid: String): Pair<Int, Int> = NetClient.Common.request({
        url = BilibiliUrl.userStat(uid)
        headers = spaceHeaders(uid)
    }) { json: JsonObject ->
        val data = json.requireOk().obj("data")
        (data["following"].IntNull ?: 0) to (data["follower"].IntNull ?: 0)
    } ?: (0 to 0)

    suspend fun requestUserInfo(uid: String, cookie: BilibiliCookie): BilibiliUser? = retry {
        val visitor = generateVisitor() ?: return@retry null
        val params = mapOf(
            "mid" to uid,
            "token" to "",
            *BilibiliEncoder.DefaultDeviceInfo,
            *BilibiliEncoder.DefaultFingerprint,
        )

        val user = NetClient.Common.request({
            url = BilibiliUrl.userInfo(BilibiliEncoder.signWbi(params, visitor))
            headers = spaceHeaders(uid)
            cookies = cookie.asCookies
        }) { json: JsonObject ->
            Fetcher.extractUser(json.requireOk())
        } ?: return@retry null

        val [followNum, fansNum] = requestUserStat(uid)
        user.copy(followNum = followNum, fansNum = fansNum)
    }

    suspend fun requestUserNotice(uid: String, cookie: BilibiliCookie): String? = retry {
        val params = mapOf(
            "mid" to uid,
            *BilibiliEncoder.DefaultDeviceInfo
        )

        NetClient.Common.request({
            url = BilibiliUrl.userNotice(BilibiliEncoder.sign(params))
            headers = spaceHeaders(uid)
            cookies = cookie.asCookies
        }) { json: JsonObject ->
            json["data"].String
        }
    }

    suspend fun requestUserDynamic(uid: String, cookie: BilibiliCookie, offset: String? = null): BilibiliPage? = retry({ it.items.isNotEmpty() }) {
        val visitor = generateVisitor() ?: return@retry null
        val params = mapOf(
            "offset" to (offset ?: ""),
            "host_mid" to uid,
            "timezone_offset" to "-480",
            "features" to BilibiliUrl.FEATURE,
            *BilibiliEncoder.DefaultDeviceInfo,
            *BilibiliEncoder.DefaultFingerprint,
        )

        NetClient.Common.request({
            url = BilibiliUrl.userDynamic(BilibiliEncoder.signWbi(params, visitor))
            headers = spaceHeaders(uid, "/dynamic")
            cookies = cookie.asCookies
        }) { json: JsonObject ->
            Fetcher.extractUserDynamic(json.requireOk())
        }
    }

    suspend fun requestDynamicDetails(id: String, cookie: BilibiliCookie): Bilibili? = retry {
        val visitor = generateVisitor() ?: return@retry null
        val params = mapOf(
            "id" to id,
            "timezone_offset" to "-480",
            "features" to BilibiliUrl.FEATURE,
            *BilibiliEncoder.DefaultDeviceInfo,
        )

        NetClient.Common.request({
            url = BilibiliUrl.dynamicDetails(BilibiliEncoder.signWbi(params, visitor))
            headers = [
                HttpHeaders.UserAgent to BilibiliEncoder.USER_AGENT,
                HttpHeaders.Referrer to BilibiliUrl.dynamicUrl(id),
                HttpHeaders.Origin to BilibiliUrl.SPACE,
                HttpHeaders.Accept to BilibiliEncoder.ACCEPT_JSON
            ]
            cookies = cookie.asCookies
        }) { json: JsonObject ->
            Fetcher.extractDynamic(json.requireOk().obj("data").obj("item"))
        }
    }

    suspend fun requestUserVideos(uid: String, cookie: BilibiliCookie, page: Int = 1, user: BilibiliUserInfo? = null): Pair<List<Bilibili>, Boolean>? = retry({ it.first.isNotEmpty() }) {
        val visitor = generateVisitor() ?: return@retry null
        val params = mapOf(
            "mid" to uid,
            "pn" to page.toString(),
            "ps" to VIDEO_PAGE_SIZE.toString(),
            "order" to "pubdate",
            "index" to "0",
            "order_avoided" to "true",
            *BilibiliEncoder.DefaultDeviceInfo,
            *BilibiliEncoder.DefaultFingerprint,
        )

        NetClient.Common.request({
            url = BilibiliUrl.userVideo(BilibiliEncoder.signWbi(params, visitor))
            headers = spaceHeaders(uid, "/video")
            cookies = cookie.asCookies
        }) { json: JsonObject ->
            val data = json.requireOk().obj("data")
            val author = user ?: BilibiliUserInfo(uid, "", "")
            val items: MutableList<Bilibili> = []
            for (video in data["list"]?.ObjectNull?.get("vlist").ArrayEmpty) {
                catchingNull { Fetcher.extractVideo(video.Object, author) }?.let { items += it }
            }
            val pageInfo = data["page"]?.ObjectNull
            val pn = pageInfo?.get("pn")?.IntNull ?: page
            val ps = pageInfo?.get("ps")?.IntNull ?: VIDEO_PAGE_SIZE
            val count = pageInfo?.get("count")?.IntNull ?: 0
            items to (pn * ps < count)
        }
    }

    suspend fun requestVideoDetails(bvid: String, cookie: BilibiliCookie): Bilibili? = retry {
        NetClient.Common.request({
            url = BilibiliUrl.videoDetails(bvid)
            headers = [
                HttpHeaders.UserAgent to BilibiliEncoder.USER_AGENT,
                HttpHeaders.Referrer to "https://www.bilibili.com/video/$bvid",
                HttpHeaders.Accept to BilibiliEncoder.ACCEPT_JSON
            ]
            cookies = cookie.asCookies
        }) { json: JsonObject ->
            Fetcher.extractVideoDetails(json.requireOk().obj("data"))
        }
    }

    suspend fun requestVideoParts(bvid: String, cookie: BilibiliCookie): List<BilibiliVideoPart>? = retry({ it.isNotEmpty() }) {
        NetClient.Common.request({
            url = BilibiliUrl.videoDetails(bvid)
            headers = [
                HttpHeaders.UserAgent to BilibiliEncoder.USER_AGENT,
                HttpHeaders.Referrer to BilibiliUrl.videoPage(bvid),
                HttpHeaders.Accept to BilibiliEncoder.ACCEPT_JSON
            ]
            cookies = cookie.asCookies
        }) { json: JsonObject ->
            val pages = json.requireOk().obj("data")["pages"].ArrayEmpty
            pages.mapNotNull { page ->
                val part = page.Object
                val cid = part["cid"].LongNull?.toString() ?: return@mapNotNull null
                BilibiliVideoPart(
                    cid = cid,
                    index = part["page"].IntNull ?: 0,
                    title = part["part"].StringNull ?: "",
                    duration = part["duration"].LongNull ?: 0L
                )
            }
        }
    }

    suspend fun requestVideoPlayUrl(bvid: String, cookie: BilibiliCookie, part: Int = 0): String? = retry({ it.isNotEmpty() }) {
        val parts = requestVideoParts(bvid, cookie) ?: return@retry null
        val target = parts.getOrNull(part) ?: return@retry null

        NetClient.Common.request({
            url = BilibiliUrl.videoPlayUrl(bvid, target.cid)
            headers = [
                HttpHeaders.UserAgent to BilibiliEncoder.USER_AGENT,
                HttpHeaders.Referrer to BilibiliUrl.videoPage(bvid),
                HttpHeaders.Accept to BilibiliEncoder.ACCEPT_JSON
            ]
            cookies = cookie.asCookies
        }) { json: JsonObject ->
            json.requireOk().obj("data")["durl"].ArrayEmpty.firstOrNull()?.Object?.get("url")?.StringNull ?: ""
        }
    }

    suspend fun requestComments(target: BilibiliCommentTarget, cookie: BilibiliCookie, next: Int = 0): Pair<List<BilibiliComment>, Int?>? = retry({ it.first.isNotEmpty() }) {
        val params = mapOf(
            "oid" to target.oid,
            "type" to target.type.toString(),
            "mode" to "3",
            "next" to next.toString(),
            "ps" to PAGE_SIZE.toString(),
            "plat" to "1",
            *BilibiliEncoder.DefaultMobileInfo,
        )

        NetClient.Common.request({
            url = BilibiliUrl.comment(BilibiliEncoder.sign(params))
            headers = commentHeaders(target)
            cookies = cookie.asCookies
        }) { json: JsonObject ->
            Fetcher.extractCommentPage(json.requireOk())
        }
    }

    suspend fun requestCommentReplies(target: BilibiliCommentTarget, root: String, cookie: BilibiliCookie, page: Int = 1): List<BilibiliSubComment>? = retry({ it.isNotEmpty() }) {
        val params = mapOf(
            "oid" to target.oid,
            "type" to target.type.toString(),
            "root" to root,
            "pn" to page.toString(),
            "ps" to PAGE_SIZE.toString(),
            *BilibiliEncoder.DefaultMobileInfo,
        )

        NetClient.Common.request({
            url = BilibiliUrl.commentReply(BilibiliEncoder.sign(params))
            headers = commentHeaders(target)
            cookies = cookie.asCookies
        }) { json: JsonObject ->
            val items: MutableList<BilibiliSubComment> = []
            for (reply in json.requireOk().obj("data")["replies"].ArrayEmpty) {
                catchingNull { Fetcher.extractSubComment(reply.Object) }?.let { items += it }
            }
            items
        }
    }

    suspend fun searchUser(keyword: String): List<BilibiliUserInfo>? = retry({ it.isNotEmpty() }) {
        val visitor = generateVisitor() ?: return@retry null
        val params = mapOf(
            "search_type" to "bili_user",
            "keyword" to keyword,
            "page" to "1",
            "page_size" to PAGE_SIZE.toString(),
        )

        NetClient.Common.request({
            url = BilibiliUrl.searchUser(BilibiliEncoder.signWbi(params, visitor))
            headers = [
                HttpHeaders.UserAgent to BilibiliEncoder.USER_AGENT,
                HttpHeaders.Referrer to BilibiliUrl.SEARCH,
                HttpHeaders.Origin to BilibiliUrl.SEARCH,
                HttpHeaders.Accept to BilibiliEncoder.ACCEPT_JSON
            ]
        }) { json: JsonObject ->
            val items: MutableList<BilibiliUserInfo> = []
            for (user in json.requireOk().obj("data")["result"].ArrayEmpty) {
                catchingNull { Fetcher.extractSearchUser(user.Object) }?.let { items += it }
            }
            items
        }
    }
}
