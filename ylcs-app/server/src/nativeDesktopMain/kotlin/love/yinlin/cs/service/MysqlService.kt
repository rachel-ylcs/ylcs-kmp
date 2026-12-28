package love.yinlin.cs.service

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import love.yinlin.cs.APIScope
import love.yinlin.cs.ServerService
import love.yinlin.cs.mysql.MysqlClient
import love.yinlin.cs.mysql.MysqlConfig
import love.yinlin.cs.mysql.MysqlException
import love.yinlin.exception.catchingError
import love.yinlin.exception.catchingNull
import love.yinlin.serialization.to
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

class MysqlService(scope: APIScope) : ServerService(scope) {
    companion {
        private val LegacyOffset = Regex("""^([+-]?)(\d{1,2})(?::?(\d{2}))?$""")

        private fun normalizeTimeZone(raw: String): String? {
            val value = raw.trim()
            if (value.isEmpty() || value.equals("SYSTEM", ignoreCase = true)) return null
            if (value.equals("Z", true) || value.equals("UTC", true) || value.equals("GMT", true)) return "UTC"
            val match = LegacyOffset.matchEntire(value) ?: return value
            val [sign, hours, minutes] = match.destructured
            val offset = (hours.toInt() * 60 + (minutes.toIntOrNull() ?: 0)) * (if (sign == "-") -1 else 1)
            if (offset !in -839 .. 840) return null
            val amount = abs(offset)
            val prefix = if (offset < 0) "-" else "+"
            return "$prefix${(amount / 60).toString().padStart(2, '0')}:${(amount % 60).toString().padStart(2, '0')}"
        }

        private fun decodeConfig(config: JsonObject): MysqlConfig {
            val fields = config.toMutableMap()
            for (key in ["idleTimeout", "maxLifetime"]) {
                val value = fields[key] as? JsonPrimitive ?: continue
                if (!value.isString) value.longOrNull?.let { fields[key] = JsonPrimitive(it.milliseconds.toIsoString()) }
            }
            val timezone = fields["timezone"] as? JsonPrimitive
            if (timezone?.isString == true) {
                val normalized = normalizeTimeZone(timezone.content)
                if (normalized == null) fields.remove("timezone")
                else fields["timezone"] = JsonPrimitive(normalized)
            }
            return JsonObject(fields).to()
        }
    }

    val client = MysqlClient()

    override val name: String = "mysql"
    override val isActive: Boolean get() = client.isActive

    override suspend fun onStart() {
        val raw = scope.engine.config[name]
        val config = if (raw == null) MysqlConfig() else catchingNull { decodeConfig(raw as JsonObject) }
        if (config == null) {
            scope.logger.warn("Service | Invalid MySQL configuration.")
            return
        }

        val error = catchingError { client.open(config) }
        if (error != null) {
            if (error !is MysqlException) throw error
            scope.logger.warn("Service | MySQL connection failed.")
            return
        }

        if (isActive) scope.logger.info("Service | MySQL Started.")
    }

    override suspend fun onClose() {
        client.close()
    }
}
