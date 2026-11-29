package love.yinlin.tpl.douyin.vm

/** VM 内部函数 */
class JsFunc {
    var c: Int = 0      // 字节码起始 offset（hex 字符）
    var l: Int = 0      // 代码长度
    var x: Any? = null  // === G（标记为 VM 函数）
    var y: Int = 0      // 调用次数
    var z: Any? = null  // 闭包 scope
    val prototype: JsObject = JsObject()
}