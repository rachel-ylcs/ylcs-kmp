package love.yinlin.nativebridge

import love.yinlin.nativeide.configureNativeForwardDeclarationsIde
import org.gradle.api.Plugin
import org.gradle.api.Project

class NativeForwardDeclarationsIdePlugin : Plugin<Project> {
    override fun apply(target: Project) {
        target.pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
            target.configureNativeForwardDeclarationsIde()
        }
    }
}
