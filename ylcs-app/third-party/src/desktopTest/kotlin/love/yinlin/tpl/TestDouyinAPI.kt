package love.yinlin.tpl

import kotlinx.coroutines.test.runTest
import love.yinlin.data.douyin.DouyinUserInfo
import love.yinlin.tpl.douyin.Acrawler
import love.yinlin.tpl.douyin.DouyinAPI
import love.yinlin.tpl.douyin.DouyinEncoder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestDouyinAPI {
    @Test
    fun testDouyinAPI() = TPTest {
        val user = DouyinUserInfo.Default[0].id

        val cookie by tp { DouyinAPI.generateCookie() }

        val items by tp { DouyinAPI.requestUserDouyin(user, cookie) }

        tpAssert { items.isNotEmpty() }

        val item = items[0]
        val commentPage by tp { DouyinAPI.requestComments(item.id, cookie) }
        tpAssert { commentPage.items.isNotEmpty() }

        val moreCommentPage by tp { DouyinAPI.requestComments(item.id, cookie, commentPage.cursor) }
        tpAssert { moreCommentPage.items.isNotEmpty() }
        tpAssert { moreCommentPage.items.any { next -> commentPage.items.none { it.id == next.id } } }

        val detail by tp { DouyinAPI.requestUser(user, cookie) }

        tpAssert { detail.user.id == user }
        tpAssert { detail.user.name.isNotEmpty() }
        tpAssert { detail.fansNum.isNotEmpty() }
    }

    // ######## 冻结基准与固定输入 ########

    val frozenTime = 1795879247000L
    val frozenRandom = 0.5
    val nonce = "06b0acac3009ac03da6a0"
    val frozenSignature = "_02B4Z6wo00f01YaCutAAAIDCeX1FLOnjrs2GoL5AAAqr88"
    val secUid = "MS4wLjABAAAATAf7yHksdW6CBPSjl9CW8k3c_x_drbwg0CVLTowlwzE"
    val fp = "verify_lq2x9k1a_YoUq2e0V_wC1f_P3Rr_4T1l_Z1k_W2m_Q1n_9Fq"
    val frozenQuery = "device_platform=webapp&aid=6383&channel=channel_pc_web&pc_client_type=1&update_version_code=170400&version_code=170400&version_name=17.4.0&cookie_enabled=true&screen_width=1536&screen_height=864&browser_language=zh-CN&browser_platform=Win32&browser_name=Chrome&browser_version=120.0.0.0&browser_online=true&engine_name=Blink&engine_version=120.0.0.0&os_name=Windows&os_version=10&cpu_core_num=8&device_memory=8&platform=PC&support_h265=1&support_dash=1&sec_user_id=$secUid&max_cursor=0&count=18&locate_query=false&show_live_replay_strategy=1&need_time_list=1&time_list_query=0&whale_cut_token=&cut_version=1&publish_video_strategy_type=2&verifyFp=$fp&fp=$fp&msToken=${"0".repeat(126)}%3D%3D"
    val frozenABogus = "xfmZ/RLDDi2sDDWv555LfY3q6-H3YDe00trEMD2f6d3P5L39HMOR9exozAXvYiujFT/nIeYjy4hbT3ohrQ2y8qwf9W0L/25gsDSkKl12so0j53inCLf/E0iE5hsAtFH8svr4iKi8owICSYyhldAJ5kIlO62-zo0/9Im="

    @Test
    fun testBytecodeResourceLoad() = runTest {
        val signer = Acrawler.create(DouyinEncoder.USER_AGENT)
        signer.init(99999999, 0)
        val signature = signer.sign("", nonce)
        assertTrue(signature.startsWith("_02B4Z6wo"), "签名前缀错误: $signature")
        assertEquals(47, signature.length)
    }

    @Test
    fun testAcSignatureFrozen() = runTest {
        val signature = DouyinEncoder.buildAcSignature(nonce, { frozenTime }, { frozenRandom })
        assertEquals(frozenSignature, signature)
    }

    @Test
    fun testABogusFrozen() {
        val actual = DouyinEncoder.aBogus(frozenQuery, { frozenRandom }, { frozenTime })
        assertEquals(frozenABogus, actual)
    }

    @Test
    fun testFingerprintFormat() {
        val fingerprint = DouyinEncoder.buildFingerprint()
        assertTrue(fingerprint.startsWith("verify_"), "指纹前缀错误: $fingerprint")

        val payload = fingerprint.removePrefix("verify_").substringAfter('_')
        assertEquals(36, payload.length)

        for (index in [8, 13, 18, 23]) assertEquals('_', payload[index])
        assertEquals('4', payload[14])
    }

    @Test
    fun testMsTokenFormat() {
        val token = DouyinEncoder.buildMsToken()
        assertEquals(128, token.length)
        assertTrue(token.endsWith("=="), "msToken 应以 == 结尾: $token")

        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+-"
        for (index in 0 ..< 126) assertTrue(token[index] in alphabet, "第 $index 位非法: ${token[index]}")
    }
}
