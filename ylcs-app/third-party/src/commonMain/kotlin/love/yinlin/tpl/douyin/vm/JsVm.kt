package love.yinlin.tpl.douyin.vm

import love.yinlin.io.ByteArrayIO
import kotlin.math.floor

/**
 * acrawler（WebMssdk 2.11.0）JSVM 栈式字节码解释器
 *
 * 精确对应 acrawler.js 内嵌的 `_$jsvmprt`（interp_readable.js）
 */
@Suppress("PrivatePropertyName", "SpellCheckingInspection", "LocalVariableName", "UNUSED_PARAMETER")
class JsVm private constructor(private val bc: ByteArrayIO, private val env: HostEnv) {
    constructor(bc: String, env: HostEnv) : this(bc.hexToByteArray(), env)

    internal constructor(bc: ByteArray, env: HostEnv) : this(ByteArrayIO(bc), env)

    // 常量池
    private val ip: MutableList<Int> = []
    private val iq: MutableList<IntArray> = []
    private val constantStrings: Array<String?>

    // 头部字段
    private var rKey = 0
    private var E = 0       // 主段起始（hex 字符偏移）
    private var Olen = 0    // 主段长度（z）

    // opcode 缓存（第二遍）
    private val B = mutableMapOf<Int, Int>()
    private val W = mutableMapOf<Int, Int>()

    // try/catch/finally 栈：t[o] = [tryInfo, catchInfo, flag]
    class TryEntry {
        var tryOff = 0
        var tryLen = 0 // 0 表示无 finally
        var catchOff = 0
        var catchLen = 0 // 0 表示无 catch
        var flag = 0
        fun hasTry() = tryOff != 0 || tryLen != 0
        fun hasCatch() = catchOff != 0 || catchLen != 0
    }

    private val t: MutableList<TryEntry> = []
    private var o = -1

    // 解释器自身引用（用于递归调用 VM 函数）
    private val Gref = ::gCall
    private val Kref = ::kCall

    init {
        parseHeader()
        constantStrings = arrayOfNulls(iq.size)
    }

    // ============ 头部解析 ============
    private fun parseHeader() {
        // magic 校验（8 字节 = 16 hex 字符）
        val sb = StringBuilder()
        for (c in 0 ..< 8) sb.append(readUnsignedByte(bc, 2 * c).toChar())
        require(sb.toString() == "HNOJ@?RC") { "error magic number $sb" }
        var m = 16
        // 读 1 字节（跳过）
        m += 8
        // r 密钥（4 字节）
        rKey = 0
        for (w in 0 ..< 4) {
            val s = m + 2 * w
            val x = readUnsignedByte(bc, s)
            rKey += (x and 3) shl (2 * w)
        }
        m += 16
        m += 8
        val z = readInt(bc, m) // 主段长度
        Olen = z
        E = m + 8 // 主段起始
        m += 8
        m += z
        val j = readUnsignedShort(bc, m) // 常量池数量
        m += 4
        // 解码常量池
        for (_ in 0 ..< j) {
            val [m1, m2] = readVarInt(bc, m)
            m += 2 * m1
            val start = ip.size
            var tt = m
            for (_ in 0 ..< m2) {
                val [t1, t2] = readVarInt(bc, tt)
                ip.add(t2)
                tt += 2 * t1
            }
            m = tt
            iq += [start, ip.size]
        }
    }

    // 指令、跳转和缓存键沿用 VM 的 hex 字符偏移，读取时统一换算为字节索引。
    private fun readUnsignedByte(b: ByteArrayIO, hexOffset: Int): Int = b.readUByte(hexOffset / 2).toInt()

    private fun readUnsignedShort(b: ByteArrayIO, hexOffset: Int): Int = b.readUShort(hexOffset / 2).toInt()

    private fun readSignedByte(b: ByteArrayIO, hexOffset: Int): Int = b.readByte(hexOffset / 2).toInt()

    private fun readSignedShort(b: ByteArrayIO, hexOffset: Int): Int = b.readShort(hexOffset / 2).toInt()

    private fun readInt(b: ByteArrayIO, hexOffset: Int): Int = b.readInt(hexOffset / 2)

    /** 变长整数（l 函数）。返回 (长度, 值)，长度单位是字节。 */
    private fun readVarInt(b: ByteArrayIO, e: Int): Pair<Int, Int> {
        var d = readUnsignedByte(b, e)  // 读 1 字节（2 hex 字符）
        if ((d shr 7) == 0) return 1 to d
        if ((d shr 6) == 2) {
            val c = readUnsignedByte(b, e + 2)
            d = d and 63
            d = (d shl 8) + c
            return 2 to d
        }
        val n = readUnsignedByte(b, e + 2)
        val i2 = readUnsignedByte(b, e + 4)
        d = d and 63
        d = (d shl 16) + (n shl 8) + i2
        return 3 to d
    }

    /** 常量池字符串。 */
    private fun cpStr(z: Int): String {
        constantStrings[z]?.let { return it }
        val range = iq[z]
        return buildString(range[1] - range[0]) {
            for (p in range[0] ..< range[1]) append((rKey xor ip[p]).toChar())
        }.also { constantStrings[z] = it }
    }

    // ============ 入口 ============
    var instrCount = 0

    fun run(): Any? {
        val deps = env.deps
        instrCount = 0
        // 原 JS：_$jsvmprt("hex", deps, []) -> K(b, E, O/2, [], deps, [])
        // 即 a=[], d=deps(scope), c=[]（this）
        return kCall(bc, E, Olen / 2, [], depsAsScope(deps), emptyList<Any?>(), null, 0)
    }

    private fun depsAsScope(deps: List<Any?>): JsObject {
        // 依赖数组作为 scope：VM 通过 d[索引] 访问
        val o = JsObject()
        o.length = deps.size
        for (i in deps.indices) o[i] = deps[i]
        return o
    }

    /** 从外部调用一个 VM 函数（如 byted_acrawler.sign）。 */
    fun callFunction(fn: JsFunc, thisArg: Any?, args: List<Any?>): Any? {
        return kCall(bc, fn.c, fn.l, args, fn.z as? JsObject, thisArg, null, 0)
    }

    // ============ 属性访问 / 辅助 ============
    private fun getProp(obj: Any?, key: Int): Any? = getProp(obj, key.toString())

    private fun getPropRaw(obj: Any?, key: Any?): Any? = when (key) {
        is Int -> getProp(obj, key)
        is Long -> getProp(obj, key.toString())
        is Double -> getProp(obj, if (key == floor(key)) key.toLong().toString() else key.toString())
        is String -> getProp(obj, key)
        else -> getProp(obj, jsToString(key))
    }

    private fun getProp(obj: Any?, key: String): Any? = when (obj) {
        is JsObject -> {
            val v = obj[key]
            if (v != null || obj.has(key)) v
            else when (key) {
                "toString" -> HostFn("Object.toString") { _, _ -> "[object Object]" }
                else -> null
            }
        }
        is JsFunc -> when (key) {
            "prototype" -> obj.prototype
            "name" -> ""
            "length" -> 0
            "toString" -> HostFn("Function.toString") { _, _ ->
                "function () {}"
            }
            else -> null
        }
        is HostFn -> when (key) {
            "prototype" -> JsObject()
            "name" -> obj.name
            "toString" -> HostFn("Function.toString") { _, _ ->
                "function () {}"
            }
            "call" -> HostFn("Function.call") { _, a ->
                obj.fn(a.getOrNull(0), a.drop(1))
            }
            "apply" -> HostFn("Function.apply") { _, a ->
                obj.fn(a.getOrNull(0), (a.getOrNull(1) as? List<Any?>) ?: [])
            }
            else -> null
        }
        is MutableList<*> -> {
            val n = key.toIntOrNull()
            @Suppress("UNCHECKED_CAST")
            if (n != null && n in obj.indices) obj[n] else env.listProp(obj as MutableList<Any?>, key)
        }
        is String -> env.strProp(obj, key)
        is Number -> env.numProp(obj.toDouble(), key)
        is Boolean -> env.numProp(if (obj) 1.0 else 0.0, key)
        else -> null
    }

    private fun objKeys(v: Any?): Any = when (v) {
        is JsObject -> v.props.keys.toMutableList()
        is MutableList<*> -> v.indices.map { it.toString() }.toMutableList()
        else -> mutableListOf<Any?>()
    }

    private fun construct(fn: Any?, args: List<Any?>): Any? {
        return env.construct(fn, args)
    }

    // ============ K 函数 ============
    private fun kCall(b: ByteArrayIO, e: Int, f: Int, a: List<Any?>, d: JsObject?, c: Any?, n: Any?, iFlag: Int): Any? {
        if (d != null && d["d"] == null) {
            d["d"] = 0
            d["$0"] = d
            d["1"] = JsObject()
        }
        val oo = JsObject()
        val l = if (d != null) (d["d"] as Int) + 1 else 0
        oo["d"] = l
        oo["$$l"] = oo
        var t2 = 0
        while (t2 < l) {
            oo["$$t2"] = d!!["$$t2"]
            t2++
        }
        oo.length = a.size
        for (t3 in a.indices) oo[t3] = a[t3]

        if (iFlag != 0 && !B.containsKey(e)) fResolve(b, e, 2 * f)
        val r = if (B.containsKey(e)) gCall(b, e, f, 0, oo, c, null, 1) else gCall(b, e, f, 0, oo, c, null, 0)
        return r.second
    }

    /** F 函数：第二遍预解析（缓存 opcode 与立即数）。 */
    private fun fResolve(b: ByteArrayIO, e: Int, f: Int) {
        var a = e
        while (a < e + f) {
            val d = readUnsignedByte(b, a)
            B[a] = d
            a += 2
            when (d) {
                72 -> {
                    W[a] = readSignedByte(b, a)
                    a += 2
                }
                5, 6, 70, 22, 23, 37, 73 -> {
                    W[a] = readSignedShort(b, a)
                    a += 4
                }
                74 -> {
                    W[a] = readInt(b, a)
                    a += 8
                }
                11, 12, 24, 26, 27, 31 -> {
                    W[a] = readUnsignedByte(b, a)
                    a += 2
                }
                10 -> {
                    W[a] = readUnsignedShort(b, a)
                    a += 4
                }
                2, 29, 30, 20 -> {
                    W[a] = readUnsignedShort(b, a)
                    a += 4
                }
            }
        }
    }

    // ============ G 解释器 ============
    // 对应原 JS：function G(b,e,f,a,c,l,m,I)
    // a=unused, c=scope, l=this, m=C-init, I=iFlag
    private fun gCall(b: ByteArrayIO, e: Int, f: Int, unused: Int, scope: JsObject?, thisArg: Any?, mParam: Any?, iFlag: Int): Pair<Int, Any?> {
        var l = thisArg // this（对应原 l）
        if (l == null) l = this
        var C: Any? = null
        var q: Any?
        var w: Any? = null
        val S: MutableList<Any?> = []
        var R = 0
        if (mParam != null) C = mParam

        var O = e
        val E = O + 2 * f
        var I = 0

        fun push(v: Any?) {
            R++
            while (S.size <= R) S.add(null)
            S[R] = v
        }

        fun pop(): Any? {
            if (R < 0 || R >= S.size) {
                if (R >= 0) R--
                return null
            }
            val v = S[R]
            R--
            return v
        }

        fun setTop(v: Any?) {
            while (S.size <= R) S.add(null)
            S[R] = v
        }

        // 主循环（第一遍 + 第二遍合一，通过 iFlag/I 判断读源）
        while (O < E) {
            instrCount++
            val j = if (I != 0) B[O]!! else readUnsignedByte(b, O)
            O += 2
            var x = 13 * j % 241
            var A = x and 3
            x = x shr 2

            // ===== A 大类 0 =====
            if (A < 1) {
                A = x and 3
                x = x shr 2
                if (A > 2) {
                    val av = x
                    when {
                        av > 10 -> push(JsUndefined)
                        av > 1 -> {
                            C = pop()
                            setTop(if (jsToNumber(S[R]) >= jsToNumber(C)) 1 else 0)
                            S[R] = S[R] == 1
                        }
                        av > -1 -> push(null)
                    }
                }
                else if (A > 1) {
                    val av = x
                    when {
                        av > 11 -> {
                            val v = pop()
                            throw JsThrow(v)
                        }
                        av > 7 -> {
                            C = pop()
                            val z = if (I != 0) W[O]!! else readUnsignedShort(b, O)
                            val key = cpStr(z)
                            O += 4
                            val obj = pop()
                            if (obj is JsObject) obj[key] = C
                            else if (obj == null || obj === JsUndefined) throw JsThrow("Cannot set properties of ${jsToString(obj)} (setting '$key')")
                            // 其余（String/Number 等）JS 非严格模式静默忽略
                        }
                        av > 5 -> {
                            val v = S[R]
                            S[R] = objKeys(v)
                        }
                        // av 0..5 无操作（原代码 else 分支只有 A>5）
                    }
                }
                else if (A > 0) {
                    val av = x
                    when {
                        av > 8 -> {
                            C = pop()
                            setTop(jsTypeOf(C))
                        }
                        av > 6 -> {
                            setTop(jsToInt32(S[R]) - 1)
                        }
                        av > 4 -> {
                            val v = pop()
                            S[R] = getPropRaw(S[R], v)
                        }
                        av > 2 -> {
                            q = pop()
                            val fn = S[R]
                            if (fn is JsFunc && fn.x === Gref) {
                                S[R] = if (fn.y >= 1) {
                                    Kref(b, fn.c, fn.l, [q], fn.z as? JsObject, w, null, 1)
                                }
                                else {
                                    fn.y++
                                    Kref(b, fn.c, fn.l, [q], fn.z as? JsObject, w, null, 0)
                                }
                            }
                            else {
                                S[R] = env.callHost(fn, null, [q])
                            }
                        }
                        // av 0..2 无操作
                    }
                }
                else {
                    val av = x
                    when {
                        av > 14 -> {
                            val z = if (I != 0) W[O]!! else readSignedShort(b, O)
                            val U = JsFunc()
                            U.c = O + 4
                            U.l = z - 2
                            U.x = Gref
                            U.y = 0
                            U.z = scope
                            setTop(U)
                            O += 2 * z - 2
                        }
                        av > 12 -> {
                            q = pop()
                            w = pop()
                            val fn = pop()
                            if (fn is JsFunc && fn.x === Gref) {
                                val args = q as? List<Any?> ?: []
                                push(if (fn.y >= 1) {
                                    Kref.invoke(b, fn.c, fn.l, args, fn.z as? JsObject, w, null, 1)
                                }
                                else {
                                    fn.y++
                                    Kref.invoke(b, fn.c, fn.l, args, fn.z as? JsObject, w, null, 0) })
                            }
                            else {
                                push(env.callHost(fn, w, q as? List<Any?> ?: []))
                            }
                        }
                        av > 5 -> {
                            C = pop()
                            setTop(if (!jsEq(S[R], C)) 1 else 0)
                            S[R] = S[R] == 1
                        }
                        av > 3 -> {
                            C = pop()
                            setTop(jsMul(S[R], C))
                        }
                        av > -1 -> {
                            val rv = pop()
                            return 1 to rv
                        }
                    }
                }
            }
            // ===== A 大类 1 =====
            else if (A < 2) {
                A = x and 3
                x = x shr 2
                if (A < 1) {
                    val av = x
                    when {
                        av > 9 -> { /* nop */ }
                        av > 7 -> {
                            C = pop()
                            setTop(jsAnd(S[R], C))
                        }
                        av > 5 -> {
                            val z = if (I != 0) W[O]!! else readUnsignedByte(b, O)
                            O += 2
                            val obj = S[R - z]
                            val args = if (z == 0) [] else S.slice(R - z + 1 .. R)
                            S[R - z] = construct(obj, args)
                            R -= z
                        }
                        av > 3 -> {
                            val z = if (I != 0) W[O]!! else readSignedShort(b, O)
                            var caught = false
                            var handled: Pair<Int, Any?>? = null
                            val cur = if (o in t.indices) t[o] else null

                            try {
                                if (cur != null) cur.flag = 1
                                val rr = gCall(b, O + 4, z - 3, 0, scope, l, null, 0)
                                if (rr.first == 1) { handled = rr }
                            } catch (err: Throwable) {
                                caught = true
                                val cc = if (o in t.indices) t[o] else null
                                if (cc != null && cc.hasCatch()) {
                                    val errVal = if (err is JsThrow) err.value else err
                                    val rr = gCall(b, cc.catchOff, cc.catchLen, 0, scope, l, errVal, 0)
                                    if (rr.first == 1) handled = rr
                                }
                            } finally {
                                val cc = if (o in t.indices) t[o] else null
                                if (cc != null && cc.hasTry() && !caught) {
                                    val rr = gCall(b, cc.tryOff, cc.tryLen, 0, scope, l, null, 0)
                                    if (rr.first == 1) handled = rr
                                }
                                if (o in t.indices) t[o] = TryEntry()
                                o--
                            }
                            if (handled != null) return handled
                            O += 2 * z - 2
                        }
                    }
                }
                else if (A < 2) {
                    val av = x
                    when {
                        av > 12 -> {
                            push(if (I != 0) W[O]!! else readSignedByte(b, O))
                            O += 2
                        }
                        av > 10 -> {
                            C = pop()
                            setTop(jsShl(S[R], C))
                        }
                        av > 8 -> {
                            val z = if (I != 0) W[O]!! else readUnsignedShort(b, O)
                            val key = cpStr(z)
                            O += 4
                            setTop(getProp(S[R], key))
                        }
                        av > 6 -> {
                            q = pop()
                            val obj = pop() as JsObject
                            obj.delete(jsToString(q))
                        }
                    }
                }
                else if (A < 3) {
                    val av = x
                    when {
                        av < 2 -> push(C)
                        av < 4 -> {
                            C = pop()
                            setTop(if (jsToNumber(S[R]) <= jsToNumber(C)) 1 else 0)
                            S[R] = S[R] == 1
                        }
                        av < 11 -> {
                            R -= 2
                            val v = S[R] as JsObject
                            val rawIdx = S[R + 1]
                            val idx = jsToInt32(rawIdx)
                            val key = if (rawIdx is Int || rawIdx is Long || rawIdx is Double || rawIdx is Float) idx.toString() else jsToString(rawIdx)
                            v[key] = S[R + 2]
                            C = S[R + 2]
                            R -= 1
                        }
                        av < 13 -> {
                            C = S[R]
                            push(C)
                        }
                    }
                }
                else {
                    val av = x
                    when {
                        av > 12 -> push(l)
                        av > 5 -> {
                            C = pop()
                            setTop(if (!jsStrictEq(S[R], C)) 1 else 0)
                            S[R] = S[R] == 1
                        }
                        av > 3 -> {
                            C = pop()
                            setTop(jsDiv(S[R], C))
                        }
                        av > 1 -> {
                            val z = if (I != 0) W[O]!! else readSignedShort(b, O)
                            if (z < 0) {
                                I = 1
                                fResolve(b, e, 2 * f)
                            }
                            O += 2 * z - 2
                        }
                        av > -1 -> {
                            setTop(if (jsTruthy(S[R])) 0 else 1)
                            S[R] = S[R] == 1
                        }
                    }
                }
            }
            // ===== A 大类 2 =====
            else if (A < 3) {
                A = x and 3
                x = x shr 2
                if (A > 2) {
                    val av = x
                    when {
                        av > 7 -> {
                            C = pop()
                            setTop(jsOr(S[R], C))
                        }
                        av > 5 -> {
                            val z = if (I != 0) W[O]!! else readUnsignedByte(b, O)
                            O += 2
                            push(scope?.get("$$z"))
                        }
                        av > 3 -> {
                            // 原：t[o][0]&&!t[o][2] ? t[o][1]=[O+4,z-3] : t[o++]=[0,[O+4,z-3],0]
                            val z = if (I != 0) W[O]!! else readSignedShort(b, O)
                            val cur = if (o in t.indices) t[o] else null
                            if (cur != null && cur.hasTry() && cur.flag == 0) {
                                cur.catchOff = O + 4
                                cur.catchLen = z - 3
                            }
                            else {
                                val e2 = TryEntry()
                                e2.catchOff = O + 4
                                e2.catchLen = z - 3
                                o++
                                while (t.size <= o) t.add(TryEntry())
                                t[o] = e2
                            }
                            O += 2 * z - 2
                        }
                    }
                }
                else if (A > 1) {
                    val av = x
                    when {
                        av < 2 -> {
                            val z = if (I != 0) W[O]!! else readUnsignedShort(b, O)
                            push(cpStr(z))
                            O += 4
                        }
                        av < 4 -> {
                            // 条件跳转：pop 栈顶，真则前进 4，否则跳转
                            if (jsTruthy(pop())) {
                                O += 4
                            }
                            else {
                                val z = if (I != 0) W[O]!! else readSignedShort(b, O)
                                if (I == 0 && z < 0) {
                                    I = 1
                                    fResolve(b, e, 2 * f)
                                }
                                O += 2 * z - 2
                            }
                        }
                        av < 6 -> {
                            C = pop()
                            setTop(jsMod(S[R], C))
                        }
                        av < 8 -> {
                            C = pop()
                            setTop(if (jsInstanceof(S[R], C)) 1 else 0)
                            S[R] = S[R] == 1
                        }
                        av < 15 -> push(false)
                    }
                }
                else if (A > 0) {
                    val av = x
                    when {
                        av < 1 -> push(env.globalObj)
                        av < 3 -> {
                            C = pop()
                            setTop(jsAdd(S[R], C))
                        }
                        av < 5 -> {
                            C = pop()
                            setTop(if (jsStrictEq(S[R], C)) 1 else 0)
                            S[R] = S[R] == 1
                        }
                        av < 14 -> {
                            C = S[R - 1]
                            q = S[R]
                            push(C)
                            push(q)
                        }
                    }
                }
                else {
                    val av = x
                    when {
                        av < 2 -> {
                            C = pop()
                            setTop(if (jsToNumber(S[R]) > jsToNumber(C)) 1 else 0)
                            S[R] = S[R] == 1
                        }
                        av < 9 -> {
                            val z = if (I != 0) W[O]!! else readUnsignedShort(b, O)
                            O += 4
                            val qq = R + 1
                            R -= z - 1
                            while (S.size <= R) S.add(null)
                            S[R] = if (z != 0) S.slice(R.coerceAtLeast(0) ..< qq.coerceAtLeast(R.coerceAtLeast(0))).toMutableList() else mutableListOf()
                        }
                        av < 11 -> {
                            val z = if (I != 0) W[O]!! else readUnsignedByte(b, O)
                            O += 2
                            C = pop()
                            scope?.set(z, C)
                        }
                        av < 13 -> {
                            C = pop()
                            setTop(jsShr(S[R], C))
                        }
                        av < 15 -> {
                            push(if (I != 0) W[O]!! else readSignedShort(b, O))
                            O += 4
                        }
                    }
                }
            }
            // ===== A 大类 3 =====
            else {
                A = x and 3
                x = x shr 2
                if (A > 2) {
                    val av = x
                    when {
                        av > 13 -> {
                            push(if (I != 0) W[O]!! else readInt(b, O))
                            O += 8
                        }
                        av > 11 -> {
                            C = pop()
                            setTop(jsUshr(S[R], C))
                        }
                        av > 9 -> push(true)
                        av > 7 -> {
                            val z = if (I != 0) W[O]!! else readUnsignedByte(b, O)
                            O += 2
                            setTop(getProp(S[R], z))
                        }
                        av > 0 -> {
                            C = pop()
                            setTop(if (jsToNumber(S[R]) < jsToNumber(C)) 1 else 0)
                            S[R] = S[R] == 1
                        }
                    }
                }
                else if (A > 1) {
                    val av = x
                    when {
                        av > 10 -> {
                            // 原：t[++o]=[[O+4,z-3],0,0]（finally 标记）
                            val z = if (I != 0) W[O]!! else readSignedShort(b, O)
                            val e2 = TryEntry()
                            e2.tryOff = O + 4
                            e2.tryLen = z - 3
                            o++
                            while (t.size <= o) t.add(TryEntry())
                            t[o] = e2
                            O += 2 * z - 2
                        }
                        av > 8 -> {
                            C = pop()
                            setTop(jsXor(S[R], C))
                        }
                        av > 6 -> {
                            C = pop()
                        }
                    }
                }
                else if (A > 0) {
                    val av = x
                    when {
                        av < 3 -> {
                            // 数组迭代器（对应原 JS 的闭包函数）：用 HostFn 承载，
                            // 不能用 `object : () -> Any?`，JS 后端禁止实现函数接口
                            var D = 0
                            val arr = S[R] as? MutableList<*>
                            val T = arr?.size ?: 0
                            push(HostFn("ArrayIterator") { _, _ ->
                                val bb = D < T
                                if (bb) {
                                    push(arr!![D])
                                    D++
                                }
                                push(bb)
                                null
                            })
                        }
                        av < 5 -> {
                            val z = if (I != 0) W[O]!! else readUnsignedByte(b, O)
                            O += 2
                            push(scope?.get(z))
                        }
                        av < 7 -> setTop(jsToInt32(S[R]) + 1)
                        av < 9 -> {
                            C = pop()
                            setTop(if (S[R] is JsObject && (S[R] as JsObject).has(jsToString(C))) 1 else 0)
                            S[R] = S[R] == 1
                        }
                    }
                }
                else {
                    val av = x
                    when {
                        av > 13 -> {
                            C = S[R]
                            S[R] = S[R - 1]
                            S[R - 1] = C
                        }
                        av > 4 -> {
                            C = pop()
                            setTop(if (jsStrictEq(S[R], C)) 1 else 0)
                            S[R] = S[R] == 1
                        }
                        av > 2 -> {
                            C = pop()
                            setTop(jsSub(S[R], C))
                        }
                        av > 0 -> {
                            val z = if (I != 0) W[O]!! else readUnsignedShort(b, O)
                            val s = cpStr(z)
                            O += 4
                            push(s.toDoubleOrNull() ?: 0.0)
                        }
                    }
                }
            }
        }
        return 0 to null
    }
}
