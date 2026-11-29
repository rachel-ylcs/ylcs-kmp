package love.yinlin.tpl.douyin

import love.yinlin.extension.DateEx
import love.yinlin.third_party.resources.Res
import love.yinlin.tpl.douyin.vm.BrowserEnv
import love.yinlin.tpl.douyin.vm.JsFunc
import love.yinlin.tpl.douyin.vm.JsObject
import love.yinlin.tpl.douyin.vm.JsVm
import kotlin.random.Random

class Acrawler private constructor(
    private val vm: JsVm,
    private val acrawlerObj: JsObject,
) {
    /**
     * 计算 `__ac_signature`。
     * @param url 请求 URL（通常空字符串 ""）
     * @param nonce `__ac_nonce` cookie 值
     */
    fun sign(url: String, nonce: String): String {
        val signFn = acrawlerObj["sign"]
        check(signFn is JsFunc) { "sign 不是 VM 函数" }
        return vm.callFunction(signFn, null, [url, nonce]) as String
    }

    /** 初始化（aid/dfp），对应 byted_acrawler.init({aid, dfp})。 */
    fun init(aid: Int, dfp: Int) {
        val initFn = acrawlerObj["init"]
        check(initFn is JsFunc) { "init 不是 VM 函数" }
        val opt = JsObject().apply {
            set("aid", aid)
            set("dfp", dfp)
        }
        vm.callFunction(initFn, acrawlerObj, [opt])
    }

    companion object {
        private const val BYTECODE_PATH = "files/acrawler.bin"

        suspend fun create(
            userAgent: String,
            clock: () -> Long = { DateEx.CurrentLong },
            random: () -> Double = { Random.nextDouble() },
        ): Acrawler {
            val env = BrowserEnv(userAgent, clock, random)
            val vm = JsVm(Res.readBytes(BYTECODE_PATH).toHexString(), env)
            vm.run()
            return Acrawler(vm, env.exportsObj)
        }
    }
}
