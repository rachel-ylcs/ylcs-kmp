package love.yinlin.tpl.douyin.vm

import love.yinlin.extension.DateEx
import love.yinlin.reflect.metaSimpleClassName
import love.yinlin.time.Clock
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 模拟浏览器宿主环境（对应 ac_sign.py 的 _SHIM）
 *
 * 关键：VM 实际调用的宿主方法非常有限（经插桩确认）：
 * - String.fromCharCode / charCodeAt / charAt / indexOf / substring / split / slice / toString
 * - Array.push / slice / join
 */
class BrowserEnv(
    private val userAgent: String,
    private val clock: () -> Long = { Clock.CurrentLong }, // 时间源（毫秒时间戳）
    private val random: () -> Double = { Random.nextDouble() }, // 随机源
) : HostEnv {
    private val noop = HostFn("noop") { _, _ -> null }

    private val nowMillis: Long get() = clock()

    private val documentObj = JsObject().apply {
        set("cookie", "")
        set("referrer", "")
        set("createElement", HostFn("document.createElement") { _, _ ->
            JsObject().apply {
                set("getContext", HostFn("canvas.getContext") { _, _ -> null })
                set("style", JsObject())
            }
        })
        set("addEventListener", noop)
        set("removeEventListener", noop)
        set("documentElement", JsObject().apply {
            set("style", JsObject())
        })
        set("body", JsObject().apply {
            set("appendChild", noop)
            set("style", JsObject())
        })
        set("getElementById", HostFn("document.getElementById") { _, _ ->
            null
        })
        set("querySelector", HostFn("document.querySelector") { _, _ ->
            null
        })
    }

    private val navigatorObj = JsObject().apply {
        set("userAgent", userAgent)
        set("platform", "Win32")
        set("language", "zh-CN")
        set("languages", mutableListOf<Any?>("zh-CN"))
        set("hardwareConcurrency", 8)
        set("webdriver", false)
        set("plugins", mutableListOf<Any?>())
        set("mimeTypes", mutableListOf<Any?>())
        set("cookieEnabled", true)
    }

    private val locationObj = JsObject().apply {
        set("protocol", "https:")
        set("href", "https://www.douyin.com/")
        set("host", "www.douyin.com")
        set("hostname", "www.douyin.com")
        set("pathname", "/")
        set("origin", "https://www.douyin.com")
        set("reload", noop)
        set("search", "")
        set("hash", "")
    }

    private val localStorageObj = JsObject().apply {
        set("getItem", HostFn("localStorage.getItem") { _, _ -> null })
        set("setItem", noop)
        set("removeItem", noop)
    }

    private val sessionStorageObj = JsObject().apply {
        set("getItem", HostFn("sessionStorage.getItem") { _, _ -> null })
        set("setItem", noop)
        set("removeItem", noop)
    }

    private val screenObj = JsObject().apply {
        set("width", 1536)
        set("height", 864)
    }

    private val performanceObj = JsObject().apply {
        set("now", HostFn("performance.now") { _, _ ->
            nowMillis.toDouble()
        })
        set("timing", JsObject().apply {
            set("navigationStart", nowMillis.toDouble())
        })
    }

    private val historyObj = JsObject().apply {
        set("length", 1)
    }

    private val consoleObj = JsObject()

    private val stringObj = JsObject()
    private val arrayObj = JsObject()
    private val mathObj = JsObject()
    private val dateObj = JsObject()
    private val jsonObj = JsObject()
    private val objectObj = JsObject()

    private val depsList: List<Any?>

    val exportsObj = JsObject()

    override val deps: List<Any?> get() = depsList
    override val globalObj: Any? field = JsObject()

    init {
        globalObj["document"] = documentObj
        globalObj["navigator"] = navigatorObj
        globalObj["location"] = locationObj
        globalObj["screen"] = screenObj
        globalObj["history"] = historyObj
        globalObj["console"] = consoleObj
        globalObj["localStorage"] = localStorageObj
        globalObj["sessionStorage"] = sessionStorageObj
        globalObj["performance"] = performanceObj
        globalObj["toString"] = HostFn("Window.toString") { _, _ ->
            "[object Window]"
        }

        stringObj["fromCharCode"] = HostFn("String.fromCharCode") { _, args ->
            val sb = StringBuilder(args.size)
            for (a in args) sb.append((((a as? Number)?.toInt() ?: 0) and 0xFFFF).toChar())
            sb.toString()
        }

        mathObj["floor"] = HostFn("Math.floor") { _, a ->
            (a.getOrNull(0) as? Number)?.let { floor(it.toDouble()).toInt() } ?: 0
        }
        mathObj["random"] = HostFn("Math.random") { _, _ ->
            random()
        }
        mathObj["abs"] = HostFn("Math.abs") { _, a ->
            (a.getOrNull(0) as? Number)?.let { abs(it.toDouble()) } ?: 0
        }
        mathObj["min"] = HostFn("Math.min") { _, a ->
            minOf((a.getOrNull(0) as? Number)?.toDouble() ?: 0.0, (a.getOrNull(1) as? Number)?.toDouble() ?: 0.0)
        }
        mathObj["max"] = HostFn("Math.max") { _, a ->
            maxOf((a.getOrNull(0) as? Number)?.toDouble() ?: 0.0, (a.getOrNull(1) as? Number)?.toDouble() ?: 0.0)
        }
        mathObj["sqrt"] = HostFn("Math.sqrt") { _, a ->
            (a.getOrNull(0) as? Number)?.let { sqrt(it.toDouble()) } ?: 0.0
        }
        mathObj["ceil"] = HostFn("Math.ceil") { _, a ->
            (a.getOrNull(0) as? Number)?.let { ceil(it.toDouble()).toInt() } ?: 0
        }

        dateObj["now"] = HostFn("Date.now") { _, _ ->
            nowMillis.toDouble()
        }

        dateObj["getTime"] = HostFn("Date.getTime") { _, _ ->
            nowMillis.toDouble()
        }

        jsonObj["stringify"] = HostFn("JSON.stringify") { _, a ->
            jsJsonStringify(a.getOrNull(0))
        }
        jsonObj["parse"] = HostFn("JSON.parse") { _, _ ->
            null
        }

        objectObj["assign"] = HostFn("Object.assign") { _, a ->
            val target = a.getOrNull(0) as? JsObject ?: return@HostFn a.getOrNull(0)
            for (i in 1 ..< a.size) {
                val src = a[i] as? JsObject ?: continue
                for ([k, v] in src.props) target.props[k] = v
            }
            target
        }

        objectObj["keys"] = HostFn("Object.keys") { _, a ->
            (a.getOrNull(0) as? JsObject)?.props?.keys?.toMutableList() as? Any ?: mutableListOf<Any?>()
        }

        objectObj["defineProperty"] = HostFn("Object.defineProperty") { _, a ->
            val obj = a.getOrNull(0) as? JsObject ?: return@HostFn a.getOrNull(0)
            val key = a.getOrNull(1)?.toString() ?: return@HostFn obj
            val desc = a.getOrNull(2) as? JsObject
            val value = desc?.props?.get("value")
            if (value != null) obj.props[key] = value
            obj
        }

        objectObj["getOwnPropertyNames"] = HostFn("Object.getOwnPropertyNames") { _, a ->
            (a.getOrNull(0) as? JsObject)?.props?.keys?.toMutableList() as? Any ?: mutableListOf<Any?>()
        }

        objectObj["prototype"] = JsObject().apply {
            set("toString", HostFn("Object.prototype.toString") { thisArg, _ ->
                when {
                    thisArg === globalObj -> "[object Window]"
                    thisArg === documentObj -> "[object HTMLDocument]"
                    thisArg === navigatorObj -> "[object Navigator]"
                    thisArg is String -> "[object String]"
                    thisArg is Number -> "[object Number]"
                    thisArg is Boolean -> "[object Boolean]"
                    thisArg is MutableList<*> -> "[object Array]"
                    thisArg is HostFn || thisArg is JsFunc -> "[object Function]"
                    thisArg == null || thisArg === JsUndefined -> "[object Undefined]"
                    else -> "[object Object]"
                }
            })
        }

        val parseIntFn = HostFn("parseInt") { _, a ->
            val s = a.getOrNull(0)
            val radix = (a.getOrNull(1) as? Number)?.toInt() ?: 10
            when (s) {
                is String -> {
                    val t = s.trim()
                    t.toLongOrNull(radix) ?: run {
                        val prefix = t.takeWhile { c -> c.digitToIntOrNull(radix) != null }
                        prefix.toLongOrNull(radix) ?: 0L
                    }
                }
                is Number -> s.toLong()
                else -> 0L
            }
        }

        // 严格对照 acrawler.js 末尾 _$jsvmprt("hex", [deps]) 的依赖数组：
        // [0]=hole [1]=hole [2]=exports [3]=module [4]=define [5]=Object [6]=undefined
        // [7]=TypeError [8]=document [9]=InstallTrigger [10]=safari [11]=Date [12]=Math
        // [13]=navigator [14]=location [15]=history [16]=Image [17]=console [18]=PluginArray
        // [19]=indexedDB [20]=DOMException [21]=parseInt [22]=String [23]=Array [24]=Error
        // [25]=JSON [26]=Promise [27]=WebSocket [28]=eval [29]=setTimeout
        // [30]=encodeURIComponent [31]=encodeURI [32]=Request [33]=Headers
        // [34]=decodeURIComponent [35]=RegExp
        depsList = [
            null, // 0 holes
            null, // 1 holes
            exportsObj, // 2 exports
            JsObject().apply { // 3 module
                set("exports", exportsObj)
            },
            null, // 4 define
            objectObj, // 5 Object
            null, // 6 undefined
            null, // 7 TypeError
            documentObj, // 8 document
            null, // 9 InstallTrigger
            null, // 10 safari
            dateObj, // 11 Date
            mathObj, // 12 Math
            navigatorObj, // 13 navigator
            locationObj, // 14 location
            historyObj, // 15 history
            null, // 16 Image
            consoleObj, // 17 console
            null, // 18 PluginArray
            null, // 19 indexedDB
            null, // 20 DOMException
            parseIntFn, // 21 parseInt
            stringObj, // 22 String
            arrayObj, // 23 Array
            null, // 24 Error
            jsonObj, // 25 JSON
            null, // 26 Promise
            null, // 27 WebSocket
            null, // 28 eval
            null, // 29 setTimeout
            null, // 30 encodeURIComponent
            null, // 31 encodeURI
            null, // 32 Request
            null, // 33 Headers
            null, // 34 decodeURIComponent
            null, // 35 RegExp
        ]
    }

    override fun callHost(fn: Any?, thisArg: Any?, args: List<Any?>): Any? = when (fn) {
        is HostFn -> fn.fn(thisArg, args)
        else -> throw JsThrow("${fn ?: "undefined"} is not a function (this=${thisArg?.metaSimpleClassName}, args=${args.size})")
    }

    override fun construct(fn: Any?, args: List<Any?>): Any {
        if (fn === dateObj) {
            val inst = JsObject()
            inst["getTime"] = dateObj["getTime"]
            inst["getTimezoneOffset"] = HostFn("Date.getTimezoneOffset") { _, _ -> -480.0 } // UTC+8
            return inst
        }
        return JsObject()
    }

    override fun strProp(s: String, key: String): Any? = when (key) {
        "length" -> s.length
        "charCodeAt" -> HostFn("String.charCodeAt") { _, a ->
            s.getOrNull((a.getOrNull(0) as? Number)?.toInt() ?: 0)?.code ?: Double.NaN
        }
        "charAt" -> HostFn("String.charAt") { _, a ->
            s.getOrNull((a.getOrNull(0) as? Number)?.toInt() ?: 0)?.toString() ?: ""
        }
        "indexOf" -> HostFn("String.indexOf") { _, a ->
            s.indexOf(a.getOrNull(0) as? String ?: "")
        }
        "substring" -> HostFn("String.substring") { _, a ->
            val x = ((a.getOrNull(0) as? Number)?.toInt() ?: 0).coerceIn(0, s.length)
            val y = ((a.getOrNull(1) as? Number)?.toInt() ?: s.length).coerceIn(0, s.length)
            s.substring(x, y)
        }
        "split" -> HostFn("String.split") { _, a ->
            s.split(a.getOrNull(0) as? String ?: "").toMutableList()
        }
        "slice" -> HostFn("String.slice") { _, a ->
            val x = ((a.getOrNull(0) as? Number)?.toInt() ?: 0).coerceIn(0, s.length)
            val y = ((a.getOrNull(1) as? Number)?.toInt() ?: s.length).coerceIn(0, s.length)
            s.substring(x, y)
        }
        "toString" -> HostFn("String.toString") { _, _ -> s }
        else -> null
    }

    override fun numProp(n: Double, key: String): Any? = when (key) {
        "toString" -> HostFn("Number.toString") { _, a ->
            val radix = (a.getOrNull(0) as? Number)?.toInt() ?: 10
            if (radix == 10) {
                if (n == floor(n) && !n.isInfinite() && n in -9.007199254740992E15 .. 9.007199254740992E15) n.toLong().toString() else n.toString()
            }
            else n.toLong().toString(radix)
        }
        else -> null
    }

    override fun listProp(l: MutableList<Any?>, key: String): Any? = when (key) {
        "length" -> l.size
        "push" -> HostFn("Array.push") { _, a ->
            l.addAll(a)
            l.size
        }
        "slice" -> HostFn("Array.slice") { _, a ->
            val x = ((a.getOrNull(0) as? Number)?.toInt() ?: 0).let { if (it < 0) l.size + it else it }.coerceIn(0, l.size)
            val y = ((a.getOrNull(1) as? Number)?.toInt() ?: l.size).let { if (it < 0) l.size + it else it }.coerceIn(0, l.size)
            l.subList(x, y).toMutableList()
        }
        "join" -> HostFn("Array.join") { _, a ->
            l.joinToString(a.getOrNull(0) as? String ?: ",")
        }
        else -> null
    }
}
