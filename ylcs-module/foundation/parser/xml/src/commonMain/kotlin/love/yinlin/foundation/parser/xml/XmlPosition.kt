package love.yinlin.foundation.parser.xml

/**
 * 源文本中的位置。[offset] 以 UTF-16 Char 计数，[line] 与 [column] 从 1 开始
 *
 * CRLF 与单个 CR 均视为一次换行
 */
data class XmlPosition(
    val offset: Int,
    val line: Int,
    val column: Int,
)
