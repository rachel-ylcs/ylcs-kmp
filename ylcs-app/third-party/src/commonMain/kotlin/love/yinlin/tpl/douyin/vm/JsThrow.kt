package love.yinlin.tpl.douyin.vm

class JsThrow(val value: Any?) : RuntimeException("vm throw: ${jsToString(value)}")
