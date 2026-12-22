package love.yinlin.foundation.parser.ini

enum class IniDuplicateKeyPolicy { LastWins, FirstWins, Reject }

enum class IniDuplicateSectionPolicy { Merge, Reject }

/**
 * INI 方言配置。
 *
 * 约定：节名与键名区分大小写；注释为行首 `#` 或 `;`；键值分隔符为第一个 `=` 或 `:`；
 * 键与值两侧空白会被裁剪；节外的键保存在无名节中（name 为 null）。
 */
data class IniConfiguration(
    val allowGlobalEntries: Boolean = true,
    val duplicateKeys: IniDuplicateKeyPolicy = IniDuplicateKeyPolicy.LastWins,
    val duplicateSections: IniDuplicateSectionPolicy = IniDuplicateSectionPolicy.Merge,
)
