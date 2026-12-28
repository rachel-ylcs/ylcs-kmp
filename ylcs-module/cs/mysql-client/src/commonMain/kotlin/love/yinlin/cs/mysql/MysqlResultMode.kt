package love.yinlin.cs.mysql

import kotlinx.serialization.json.JsonObject

internal sealed interface MysqlResultMode {
    val decoder: MysqlRowDecoder

    data object EXECUTION : MysqlResultMode {
        override val decoder: MysqlRowDecoder = MysqlRowDecoder.Raw
    }

    class Single(override val decoder: MysqlRowDecoder) : MysqlResultMode {
        companion {
            val Raw = Single(MysqlRowDecoder.Raw)
        }
    }

    class EachRow(
        override val decoder: MysqlRowDecoder,
        val typed: MysqlRowDecoder.TypedRows<*>? = null,
        val consume: (JsonObject) -> Unit,
    ) : MysqlResultMode
}
