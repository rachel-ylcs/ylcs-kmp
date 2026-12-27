package love.yinlin.serialization.custom

import love.yinlin.annotation.CompatibleRachelApi
import love.yinlin.reflect.metaClassName
import love.yinlin.serialization.StringSerializer

@OptIn(CompatibleRachelApi::class)
object ByteArraySerializer : StringSerializer<ByteArray>(metaClassName<ByteArray>()) {
    override fun encode(value: ByteArray): String = value.toHexString(format = HexFormat.UpperCase)
    override fun decode(value: String): ByteArray = value.hexToByteArray(format = HexFormat.UpperCase)
}
