package love.yinlin.benchmark.core

import kotlinx.benchmark.*
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import love.yinlin.serialization.GlobalJson
import love.yinlin.serialization.jsonObject
import love.yinlin.serialization.parseJson
import love.yinlin.serialization.parseJsonValue
import love.yinlin.serialization.toJsonString

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class JsonBenchmark {
    @Param("32", "256")
    var records: Int = 32

    private var source: String = ""
    private var tree: JsonElement = JsonArray([])
    private var decoded: List<Map<String, JsonElement>> = []

    @Setup
    open fun prepare() {
        source = buildString {
            append('[')
            for (index in 0 ..< records) {
                if (index > 0) append(',')
                append("""{"id":$index,"name":"record $index","score":${index + 0.5},"active":${index % 2 == 0},"tags":["alpha","beta","gamma"]}""")
            }
            append(']')
        }
        tree = source.parseJson
        decoded = source.parseJsonValue()
    }

    @Benchmark
    open fun parseTree(): Int = (source.parseJson as JsonArray).size

    @Benchmark
    open fun parseDecoded(): Int = source.parseJsonValue<List<Map<String, JsonElement>>>().size

    @Benchmark
    open fun encodeTree(): Int = GlobalJson.encodeToString(JsonElement.serializer(), tree).length

    @Benchmark
    open fun encodeDecoded(): Int = decoded.toJsonString().length

    @Benchmark
    open fun buildDsl(): Int = jsonObject {
        arr("records") {
            for (index in 0 ..< records) {
                obj {
                    "id" with index
                    "name" with "record $index"
                    "score" with index + 0.5
                    "active" with (index % 2 == 0)
                    arr("tags") {
                        add("alpha")
                        add("beta")
                        add("gamma")
                    }
                }
            }
        }
    }.size
}
