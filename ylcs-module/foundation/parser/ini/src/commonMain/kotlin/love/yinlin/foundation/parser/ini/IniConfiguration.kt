package love.yinlin.foundation.parser.ini

/**
 * INI 方言配置
 */
data class IniConfiguration(
    val allowGlobalEntries: Boolean = true,
    val duplicateKeys: IniDuplicateKeyPolicy = IniDuplicateKeyPolicy.LastWins,
    val duplicateSections: IniDuplicateSectionPolicy = IniDuplicateSectionPolicy.Merge,
)
