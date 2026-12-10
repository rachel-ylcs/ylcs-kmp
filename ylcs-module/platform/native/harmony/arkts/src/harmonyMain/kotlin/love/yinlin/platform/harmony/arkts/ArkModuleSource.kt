package love.yinlin.platform.harmony.arkts

sealed interface ArkModuleSource {
    data class System(val name: String) : ArkModuleSource
    data class Application(val path: String, val moduleInfo: String) : ArkModuleSource
}
