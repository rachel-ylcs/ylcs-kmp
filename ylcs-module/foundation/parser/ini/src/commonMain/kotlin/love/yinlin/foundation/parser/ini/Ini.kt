package love.yinlin.foundation.parser.ini

import org.intellij.lang.annotations.Language

class Ini(val configuration: IniConfiguration = IniConfiguration()) {
    fun parse(@Language("Ini") source: String): IniDocument = IniParser(source, configuration).parse()
    fun encodeToString(document: IniDocument): String = IniWriter().write(document)

    companion object {
        val Default: Ini = Ini()

        fun parse(@Language("Ini") source: String): IniDocument = Default.parse(source)
        fun encodeToString(document: IniDocument): String = Default.encodeToString(document)
    }
}
