package love.yinlin.tpl

import love.yinlin.data.bilibili.BilibiliUserInfo
import love.yinlin.tpl.bilibili.BilibiliAPI
import kotlin.test.Test

class TestBilibiliAPI {
    @Test
    fun testBilibiliAPI() = TPTest {
        val uid = BilibiliUserInfo.Default[0].id

        val cookie by tp { BilibiliAPI.generateCookie() }
        tpAssert { cookie.buvid3.isNotEmpty() && cookie.buvid4.isNotEmpty() }

        // 用户信息
        val user by tp { BilibiliAPI.requestUserInfo(uid, cookie) }
        tpAssert { user.user.id == uid }
        tpAssert { user.user.name.isNotEmpty() }
        tpAssert { user.user.avatar.isNotEmpty() }

        // 公告
        val notice by tp { BilibiliAPI.requestUserNotice(uid, cookie) }
        tpAssert { notice.isNotEmpty() }

        // 关注 / 粉丝数来自独立接口
        tpAssert { user.fansNum > 0 }
        tpAssert { user.followNum > 0 }

        // 作品列表（动态）
        val page by tp { BilibiliAPI.requestUserDynamic(uid, cookie) }
        val items = page.items
        tpAssert { items.isNotEmpty() }

        val nextPage by tp { BilibiliAPI.requestUserDynamic(uid, cookie, page.cursor) }
        tpAssert { nextPage.items.isNotEmpty() }
        if (page.cursor != null) tpAssert { nextPage.items.none { next -> items.any { it.id == next.id } } }

        // 投稿列表（视频）
        val videoPage by tp { BilibiliAPI.requestUserVideos(uid, cookie, 1, user.user) }
        val [videos, hasMore] = videoPage
        tpAssert { videos.isNotEmpty() }
        tpAssert { hasMore }
        tpAssert { videos.all { it.target.type == 1 } }

        // 视频详情
        val video = videos.first()
        val videoDetails by tp { BilibiliAPI.requestVideoDetails(video.id, cookie) }
        tpAssert { videoDetails.id == video.id }
        tpAssert { videoDetails.target.oid == video.target.oid }
        tpAssert { videoDetails.data.playNum != null }

        // 分P列表
        val parts by tp { BilibiliAPI.requestVideoParts(video.id, cookie) }
        tpAssert { parts.isNotEmpty() }
        tpAssert { parts.first().cid.isNotEmpty() }

        // 播放直链
        val playUrl by tp { BilibiliAPI.requestVideoPlayUrl(video.id, cookie) }
        tpAssert { playUrl.startsWith("http") }

        // 评论区
        val item = items.firstOrNull { it.data.commentNum > 0 } ?: items.first()
        val comments by tp { BilibiliAPI.requestComments(item.target, cookie) }
        val [commentItems, commentOffset] = comments
        tpAssert { commentItems.isNotEmpty() }

        val nextComments by tp { BilibiliAPI.requestComments(item.target, cookie, commentOffset ?: 0) }
        if (commentOffset != null) {
            tpAssert { nextComments.first.isNotEmpty() }
            tpAssert { nextComments.first.none { next -> commentItems.any { it.id == next.id } } }
        }

        // 楼中楼
        val comment = commentItems.firstOrNull { it.data.commentNum > 0 }
        if (comment != null) {
            val replies by tp { BilibiliAPI.requestCommentReplies(item.target, comment.id, cookie) }
        }

        // 昵称搜索
        val search by tp { BilibiliAPI.searchUser("银临") }
        tpAssert { search.any { it.id == uid } }

        // 作品详情
        val details by tp { BilibiliAPI.requestDynamicDetails(item.id, cookie) }
        tpAssert { details.id == item.id }
        tpAssert { details.target.oid == item.target.oid }
    }
}
