package love.yinlin.repository

import org.gradle.api.Project
import org.gradle.api.file.RegularFile
import org.gradle.api.initialization.Settings
import org.gradle.kotlin.dsl.getByType
import java.io.Serializable
import java.util.Properties

@Suppress("unused")
class LocalProperties private constructor(private val values: Map<String, String>, val harmony: Boolean) : Serializable {
    val mirror: String? get() = this["mirror"]
    val androidKeyName: String? get() = this["androidKeyName"]
    val androidKeyPassword: String? get() = this["androidKeyPassword"]
    val nativeCompose: Boolean = !this["rachel.native.compose"]?.trim().equals("false", ignoreCase = true)

    operator fun get(key: String): String? = values[key]

    companion object {
        @Suppress("UnstableApiUsage")
        internal fun load(settings: Settings, propertiesFile: RegularFile = settings.layout.settingsDirectory.file("local.properties")): LocalProperties {
            val providers = settings.providers
            val values = try {
                val contents = providers.fileContents(propertiesFile).asBytes.get()
                val properties = Properties()
                contents.inputStream().use { properties.load(it) }
                properties.stringPropertyNames().associateWith { properties.getProperty(it) }
            }
            catch (_: Exception) {
                emptyMap()
            }
            val effective = values.toMutableMap()
            for (flag in listOf("rachel.native.compose", "rachel.harmony")) {
                providers.gradleProperty(flag).orNull?.let { effective[flag] = it }
            }
            val os = providers.systemProperty("os.name").get()
            val arch = providers.systemProperty("os.arch").get().lowercase()
            val windows = os.startsWith("Windows", ignoreCase = true)
            val linux = os.startsWith("Linux", ignoreCase = true)
            val supported = (windows || linux) && arch in setOf("amd64", "x86_64")
            val enabled = !effective["rachel.harmony"]?.trim().equals("false", ignoreCase = true)
            return LocalProperties(effective, supported && enabled)
        }
    }
}

val Settings.localProperties: LocalProperties get() = extensions.getByType<LocalProperties>()
val Project.localProperties: LocalProperties get() = extensions.getByType<LocalProperties>()
