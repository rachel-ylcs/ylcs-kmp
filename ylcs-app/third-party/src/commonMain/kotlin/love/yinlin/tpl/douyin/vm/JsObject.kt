package love.yinlin.tpl.douyin.vm

/** JS 对象 */
class JsObject {
    val props = LinkedHashMap<String, Any?>()

    operator fun get(key: String): Any? = props[key]
    operator fun set(key: String, value: Any?) {
        props[key] = value
    }

    operator fun get(key: Int): Any? = props[key.toString()]
    operator fun set(key: Int, value: Any?) {
        props[key.toString()] = value
    }

    fun has(key: String): Boolean = props.containsKey(key)
    fun delete(key: String): Boolean = props.remove(key) != null

    var length: Int
        get() = (props["length"] as? Int) ?: 0
        set(v) { props["length"] = v }
}
