package love.yinlin.tpl.bilibili

import androidx.compose.runtime.Stable

@Stable
object BilibiliUrl {
    const val LANDPAGE = "https://www.bilibili.com/"
    const val ORIGIN = "https://www.bilibili.com"
    const val SPACE = "https://space.bilibili.com"
    const val SEARCH = "https://search.bilibili.com"
    const val API = "https://api.bilibili.com"
    const val NAV = "$API/x/web-interface/nav"
    const val FINGER = "$API/x/frontend/finger/spi"
    const val COMMENT = "$API/x/v2/reply/main"
    const val COMMENT_REPLY = "$API/x/v2/reply/reply"

    const val FEATURE = "itemOpusStyle,listOnlyfans,opusBigCover,onlyfansVote,forwardListHidden,decorationCard,commentsNewVersion,onlyfansAssetsV2,ugcDelete,onlyfansQaCard,avatarAutoTheme,sunflowerStyle,cardsEnhance,eva3CardOpus,eva3CardVideo,eva3CardComment,eva3CardUser"

    fun userInfo(params: String): String = "$API/x/space/wbi/acc/info?$params"
    fun userNotice(params: String): String = "$API/x/space/notice?$params"
    fun userStat(uid: String): String = "$API/x/relation/stat?vmid=$uid"
    fun userDynamic(params: String): String = "$API/x/polymer/web-dynamic/v1/feed/space?$params"
    fun dynamicDetails(params: String): String = "$API/x/polymer/web-dynamic/v1/detail?$params"
    fun userVideo(params: String): String = "$API/x/space/wbi/arc/search?$params"
    fun videoDetails(bvid: String): String = "$API/x/web-interface/view?bvid=$bvid"
    // platform=html5 返回的直链不校验 Referer，可直接交给站内播放器；qn=64 即 720P
    fun videoPlayUrl(bvid: String, cid: String): String = "$API/x/player/playurl?bvid=$bvid&cid=$cid&fnval=1&qn=64&platform=html5&high_quality=1&fourk=1"
    fun searchUser(params: String): String = "$API/x/web-interface/wbi/search/type?$params"
    fun comment(params: String): String = "$COMMENT?$params"
    fun commentReply(params: String): String = "$COMMENT_REPLY?$params"

    fun userUrl(uid: String): String = "$SPACE/$uid"
    fun dynamicUrl(id: String): String = "https://t.bilibili.com/$id"
    fun videoUrl(oid: String): String = "https://www.bilibili.com/video/av$oid"
    fun videoPage(bvid: String): String = "https://www.bilibili.com/video/$bvid"
}
