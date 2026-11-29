package love.yinlin.tpl.douyin.vm

/**
 * 宿主环境接口：VM 执行时访问的浏览器全局对象（document/navigator/location 等）
 * 签名算法只依赖有限的几个属性，这里提供最小实现
 */
interface HostEnv {
    /** 全局对象 g（window/globalThis）。 */
    val globalObj: Any?

    /**
     * 依赖数组（对应 acrawler.js 末尾 _$jsvmprt 的第二个参数 e）
     *
     * VM 通过 scope 索引访问这些宿主对象：
     *
     * [0]=undefined [1]=exports [2]=module [3]=define [4]=Object [5]=undefined [6]=TypeError
     *
     * [7]=document [8]=InstallTrigger [9]=safari [10]=Date [11]=Math [12]=navigator [13]=location
     *
     * [14]=history [15]=Image [16]=console [17]=PluginArray [18]=indexedDB [19]=DOMException
     *
     * [20]=parseInt [21]=String [22]=Array [23]=Error [24]=JSON [25]=Promise [26]=WebSocket
     *
     * [27]=eval [28]=setTimeout [29]=encodeURIComponent [30]=encodeURI [31]=Request [32]=Headers
     *
     * [33]=decodeURIComponent [34]=RegExp
     */
    val deps: List<Any?>

    /** 宿主函数调用（VM 调用宿主 JS 函数）。 */
    fun callHost(fn: Any?, thisArg: Any?, args: List<Any?>): Any?

    /** new 构造器调用（VM 执行 new fn(...)）。 */
    fun construct(fn: Any?, args: List<Any?>): Any? = JsObject()

    /** 字符串属性访问。 */
    fun strProp(s: String, key: String): Any?

    /** 数字属性访问（Number.prototype 方法）。 */
    fun numProp(n: Double, key: String): Any?

    /** 数组属性访问（非数字索引）。 */
    fun listProp(l: MutableList<Any?>, key: String): Any?
}
