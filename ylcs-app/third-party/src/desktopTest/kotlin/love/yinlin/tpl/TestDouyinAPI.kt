package love.yinlin.tpl

import kotlinx.coroutines.test.runTest
import love.yinlin.data.douyin.DouyinUserInfo
import love.yinlin.tpl.douyin.Acrawler
import love.yinlin.tpl.douyin.DouyinAPI
import love.yinlin.tpl.douyin.DouyinCookie
import love.yinlin.tpl.douyin.DouyinEncoder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 抖音链路测试：生产路径一条（TPTest 真实请求）+ 每个关键步骤的离线断言。
 *
 * 离线用例依赖"冻结注入"（固定 `Date.now` 与 `Math.random`）才能与参考实现逐字节对拍，
 * 基准来源：
 * ```
 * # __ac_signature（Node）
 * cd dyin_test/douyin-nodejs && node frozen_clean.js
 * # Date.now = 1795879247000, Date.prototype.getTime 同, Math.random = 0.5
 *
 * # a_bogus（Python）
 * cd dyin_test && python gen_abogus_vector.py
 * ```
 */
class TestDouyinAPI {
    // ######## 冻结基准与固定输入 ########

    private val frozenTime = 1795879247000L
    private val frozenRandom = 0.5

    private val nonce = "06b0acac3009ac03da6a0"
    private val frozenSignature = "_02B4Z6wo00f01YaCutAAAIDCeX1FLOnjrs2GoL5AAAqr88"

    private val secUid = "MS4wLjABAAAATAf7yHksdW6CBPSjl9CW8k3c_x_drbwg0CVLTowlwzE"
    private val fp = "verify_lq2x9k1a_YoUq2e0V_wC1f_P3Rr_4T1l_Z1k_W2m_Q1n_9Fq"
    private val msToken = "0".repeat(126) + "=="

    // 与 Python 参考实现 urlencode 后的 query 完全一致（含 msToken 的 %3D 转义）
    private val frozenQuery =
        "device_platform=webapp&aid=6383&channel=channel_pc_web&pc_client_type=1&update_version_code=170400&version_code=170400&version_name=17.4.0&cookie_enabled=true&screen_width=1536&screen_height=864&browser_language=zh-CN&browser_platform=Win32&browser_name=Chrome&browser_version=120.0.0.0&browser_online=true&engine_name=Blink&engine_version=120.0.0.0&os_name=Windows&os_version=10&cpu_core_num=8&device_memory=8&platform=PC&support_h265=1&support_dash=1&sec_user_id=$secUid&max_cursor=0&count=18&locate_query=false&show_live_replay_strategy=1&need_time_list=1&time_list_query=0&whale_cut_token=&cut_version=1&publish_video_strategy_type=2&verifyFp=$fp&fp=$fp&msToken=${"0".repeat(126)}%3D%3D"

    private val frozenABogus =
        "xfmZ/RLDDi2sDDWv555LfY3q6-H3YDe00trEMD2f6d3P5L39HMOR9exozAXvYiujFT/nIeYjy4hbT3ohrQ2y8qwf9W0L/25gsDSkKl12so0j53inCLf/E0iE5hsAtFH8svr4iKi8owICSYyhldAJ5kIlO62-zo0/9Im="

    private val cookie = DouyinCookie(
        ttwid = "ttwid",
        fp = fp,
        msToken = msToken,
        uifid = "uifid",
        acNonce = "nonce",
        acSignature = "signature"
    )

    // ######## ① 生产 API（真实网络） ########

    /**
     * 生产路径：建访客身份链 → 拉作品列表。
     *
     * 流程对齐参考实现 douyin_user_posts.py：
     * 首次 GET 拿 `__ac_nonce` → 算 `__ac_signature` → 二次 GET 拿 `ttwid` / `UIFID_TEMP`
     * → 置 `UIFID=UIFID_TEMP` → 带三件套签名请求作品列表。
     *
     * 建会话与目标用户无关：`generateCookie()` 不接受 secUid（访客身份一次会话内通用），
     * 目标用户只出现在作品接口的 query 与 Referer 里。
     *
     * 注意：受抖音频率风控影响（同 IP 高频建会话会返回挑战页），失败时先等一会再跑。
     */
    @Test
    fun testDouyinAPI() = TPTest {
        val user = DouyinUserInfo.Default[0].id

        val cookie by tp { DouyinAPI.generateCookie() }

        val items by tp {
            // 访客身份刚建立时首个请求偶发空 body，重试一次
            DouyinAPI.requestUserDouyin(user, cookie) ?: DouyinAPI.requestUserDouyin(user, cookie)
        }

        tpAssert("作品列表为空") { items.isNotEmpty() }
    }

    // ######## ② 字节码资源装载 + VM 主段执行 ########

    /** 异步读取 `composeResources/files/acrawler.bin` 并跑通 VM 主段，签名器可直接出签名。 */
    @Test
    fun testBytecodeResourceLoad() = runTest {
        val signer = Acrawler.create(DouyinEncoder.USER_AGENT)
        signer.init(99999999, 0)
        val signature = signer.sign("", nonce)
        assertTrue(signature.startsWith("_02B4Z6wo"), "签名前缀错误: $signature")
        assertEquals(47, signature.length, "签名长度应为 47，实际 ${signature.length}: $signature")
    }

    // ######## ③ __ac_signature 逐字节基准 ########

    /**
     * 冻结 `Date.now` / `Math.random` 后与 Node 参考实现逐字节一致。
     *
     * 覆盖整个 VM 语义：栈操作、this 绑定、32 位溢出、属性 key 类型、try/catch 栈、
     * 可变数组 length、环境指纹位掩码等，任何一处偏差都会让签名变化。
     */
    @Test
    fun testAcSignatureFrozen() = runTest {
        val signature = DouyinEncoder.buildAcSignature(nonce, { frozenTime }, { frozenRandom })
        assertEquals(frozenSignature, signature)
    }

    // ######## ④ 作品列表 query 编码 ########

    /** 参数顺序与转义必须与参考实现一致：a_bogus 是对整串 query 签名。 */
    @Test
    fun testQueryEncoding() {
        assertEquals(frozenQuery, DouyinEncoder.buildQuery(secUid, cookie))
    }

    // ######## ⑤ a_bogus 逐字节基准 ########

    /**
     * 冻结时间与随机源后与 Python 参考实现逐字节一致。
     *
     * 覆盖：SM3 双层摘要、UA 的 RC4+S3 混淆、时间戳高字节（`ts / 2^32`，先转 Int 会丢位）、
     * 窗口指纹拼装、最终 RC4 + 自定义 Base64。
     */
    @Test
    fun testABogusFrozen() {
        val actual = DouyinEncoder.aBogus(frozenQuery, { frozenRandom }, { frozenTime })
        assertEquals(frozenABogus, actual)
    }

    // ######## ⑥ 指纹 s_v_web_id ########

    /** 格式：`verify_{base36 时间戳}_{36 位载荷}`，载荷固定位置为 `_`，第 14 位为 `4`。 */
    @Test
    fun testFingerprintFormat() {
        val fingerprint = DouyinEncoder.buildFingerprint()
        assertTrue(fingerprint.startsWith("verify_"), "指纹前缀错误: $fingerprint")

        // base36 只含 0-9a-z，不含下划线，因此第一个下划线就是分隔符
        val payload = fingerprint.removePrefix("verify_").substringAfter('_')
        assertEquals(36, payload.length, "载荷长度应为 36，实际 ${payload.length}: $payload")

        for (index in [8, 13, 18, 23]) assertEquals('_', payload[index], "载荷第 $index 位应为下划线: $payload")
        assertEquals('4', payload[14], "载荷第 14 位应为 4: $payload")
    }

    // ######## ⑦ msToken ########

    /** 128 位，末两位固定 `==`，其余来自 64 字符表（含 `+` / `-`）。 */
    @Test
    fun testMsTokenFormat() {
        val token = DouyinEncoder.buildMsToken()
        assertEquals(128, token.length, "msToken 长度应为 128，实际 ${token.length}")
        assertTrue(token.endsWith("=="), "msToken 应以 == 结尾: $token")

        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+-"
        for (index in 0 ..< 126) assertTrue(token[index] in alphabet, "第 $index 位非法: ${token[index]}")
    }

    // ######## ⑧ Cookie 打包 ########

    /** 访客身份链要带齐 7 个 cookie，且 `UIFID` 必须等于 `UIFID_TEMP`（Argus 校验点）。 */
    @Test
    fun testCookiePayload() {
        val cookies = cookie.asCookies
        val expected = ["ttwid", "s_v_web_id", "msToken", "UIFID_TEMP", "UIFID", "__ac_nonce", "__ac_signature"]
        assertEquals(expected.size, cookies.size, "cookie 数量不符: ${cookies.keys}")
        for (name in expected) assertTrue(cookies.containsKey(name), "缺少 cookie: $name")

        assertEquals("ttwid", cookies["ttwid"]?.value)
        assertEquals(fp, cookies["s_v_web_id"]?.value)
        assertEquals(msToken, cookies["msToken"]?.value)
        assertEquals("uifid", cookies["UIFID_TEMP"]?.value)
        assertEquals(cookies["UIFID_TEMP"]?.value, cookies["UIFID"]?.value, "UIFID 必须等于 UIFID_TEMP")
        assertEquals("nonce", cookies["__ac_nonce"]?.value)
        assertEquals("signature", cookies["__ac_signature"]?.value)
    }
}
