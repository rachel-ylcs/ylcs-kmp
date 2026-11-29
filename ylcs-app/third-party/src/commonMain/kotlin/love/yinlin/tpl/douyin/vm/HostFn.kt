package love.yinlin.tpl.douyin.vm

/** 宿主函数（JS 原生方法，如 String.fromCharCode、Array.push）。 */
class HostFn(
    val name: String,
    val fn: (thisArg: Any?, args: List<Any?>) -> Any?
)
