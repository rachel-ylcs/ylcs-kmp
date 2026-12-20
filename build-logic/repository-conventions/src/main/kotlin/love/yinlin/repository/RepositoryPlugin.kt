package love.yinlin.repository

import love.yinlin.gradle.GeneratedBuildSources
import love.yinlin.adaptation.AdaptationSettingsPlugin
import love.yinlin.adaptation.AdaptationModules
import love.yinlin.adaptation.declaresHarmonyTarget
import love.yinlin.repository.environment.RepositoryEnvironmentCheck
import love.yinlin.repository.nativecompose.NativeSourceCatalog
import love.yinlin.repository.nativecompose.nativeComposeMaintainer
import love.yinlin.repository.openharmony.configureRepositoryHarmonyDistribution
import love.yinlin.repository.openharmony.configureRepositoryHarmonyTasks
import love.yinlin.repository.upstream.UpstreamSources
import love.yinlin.repository.upstream.registerUpstreamSources
import org.gradle.api.IsolatedAction
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.dsl.RepositoryHandler
import org.gradle.api.initialization.Settings
import org.gradle.api.model.ObjectFactory
import org.gradle.kotlin.dsl.maven
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import javax.inject.Inject

@Suppress("unused", "UnstableApiUsage")
class RepositoryPlugin @Inject constructor(private val objects: ObjectFactory) : Plugin<Settings> {
    override fun apply(target: Settings) {
        target.pluginManager.apply(AdaptationSettingsPlugin::class.java)
        val configuration = RepositorySettings()
        val localProperties = LocalProperties.load(target)
        val nativeCompose = localProperties.nativeCompose
        val harmony = localProperties.harmony
        configuration.rachel.native.composeEnabled = nativeCompose
        configuration.harmonyEnabled = harmony
        val extras = target.gradle.extensions.extraProperties
        extras.set("rachel.native.compose", nativeCompose)
        extras.set("rachel.harmony", harmony)
        target.extensions.add("repository", configuration)
        target.extensions.add("localProperties", localProperties)
        RepositoryEnvironmentCheck(target, localProperties).check()
        val nativeWorkspace = if (nativeCompose) target.nativeComposeMaintainer(configuration) else null
        nativeWorkspace?.let { target.extensions.getByType(AdaptationModules::class.java).generatedDirectory(it.resolve("adaptations").path) }
        if (target.providers.gradleProperty("rachel.adaptation.publish").orNull == "true") {
            target.apply(mapOf("from" to target.settingsDir.resolve("build-logic/gradle/adaptation-publications.settings.gradle.kts")))
        }
        if (harmony) {
            target.apply(mapOf("from" to target.settingsDir.resolve("open-harmony/gradle/workspace.settings.gradle.kts")))
            val importHarmonyProjects = target.providers.systemProperty("idea.sync.active").orNull == "true"
            extras.set("rachel.harmony.ideaProjects", importHarmonyProjects)
            // Only the Harmony build owns the OHOS source roots during IDEA import.
            target.includeBuild(if (importHarmonyProjects) "gradle/harmony" else "open-harmony/workspace") {
                name = "rachel-harmony-ports"
            }
        }
        val harmonyWorkspace = if (harmony) extras.get("rachel.harmony.workspace") as File else null
        println(UpstreamSources.report(target.settingsDir, nativeWorkspace, harmonyWorkspace))
        target.gradle.settingsEvaluated {
            configureSettings(target, configuration)
            // The project version catalog extension is not installed yet in beforeProject.
            val skikoVersion = NativeSourceCatalog(target.settingsDir).versions.getValue("skiko")
            val bytes = ByteArrayOutputStream().use { buffer ->
                ObjectOutputStream(buffer).use { it.writeObject(configuration) }
                buffer.toByteArray()
            }
            target.gradle.lifecycle.beforeProject(ConfigureRepository(bytes, target.settingsDir.absolutePath, localProperties, nativeWorkspace, skikoVersion))
            target.gradle.lifecycle.afterProject(ConfigureCommonizerDiagnostics())
        }
    }

    private fun configureSettings(target: Settings, configuration: RepositorySettings) {
        configuration.name?.let { target.rootProject.name = it }
        if (configuration.typeSafeProjectAccessors) target.enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
        target.include(*configuration.modulePaths.toTypedArray())
        val properties = target.localProperties
        configureRepositories(target.pluginManagement.repositories, properties, plugins = true)
        target.dependencyResolutionManagement {
            configureRepositories(repositories, properties, plugins = false)
            versionCatalogs {
                create("libs") {
                    from(objects.fileCollection().from(target.layout.settingsDirectory.file("libs.versions.toml")))
                }
            }
        }
    }

    private fun configureRepositories(target: RepositoryHandler, properties: LocalProperties, plugins: Boolean) {
        with(target) {
            val mirror = properties.mirror?.removeSuffix("/")
            if (mirror != null) {
                maven("$mirror/central")
                maven("$mirror/google")
                if (plugins) maven("$mirror/gradle-plugin")
            }
            mavenCentral()
            google()
            if (plugins) gradlePluginPortal()
            else maven("https://redirector.kotlinlang.org/maven/compose-dev") {
                content { includeGroup("org.jetbrains.skiko") }
            }
        }
    }
}

@Suppress("UnstableApiUsage")
internal class ConfigureRepository(
    private val data: ByteArray,
    private val rootDirectory: String,
    private val localProperties: LocalProperties,
    private val nativeWorkspace: File?,
    private val skikoVersion: String,
) : IsolatedAction<Project> {
    override fun execute(target: Project) {
        val configuration = ObjectInputStream(ByteArrayInputStream(data)).use { it.readObject() as RepositorySettings }
        val defaults = configuration.rachel
        val app = configuration.ylcs.app
        val root = File(rootDirectory)
        target.dependencies.components.all {
            if (id.group.startsWith("org.jetbrains.compose.")) {
                allVariants {
                    withDependencies {
                        filter { it.group == "org.jetbrains.skiko" }.forEach { dependency ->
                            dependency.version { require(skikoVersion) }
                        }
                    }
                }
            }
        }
        defaults.namespace = configuration.namespace
        defaults.organization = configuration.organization
        defaults.copyright = configuration.copyright
        defaults.versionCode = configuration.versionCode
        defaults.desktop.packageVersion = configuration.versionName
        defaults.desktop.licenseFile = root.resolve("LICENSE").absolutePath
        defaults.native.outputDirectory = root.resolve(defaults.native.outputDirectory ?: "artifacts/desktopNative").absolutePath
        defaults.native.jniHeadersDirectory = root.resolve(defaults.native.jniHeadersDirectory ?: "artifacts/include").absolutePath
        defaults.publishing.apply {
            version = configuration.versionName
            homepage = configuration.homepage
            developerId = app.name
            developerName = app.displayName
            scmConnection = "scm:git:git${configuration.homepage.removePrefix("https")}.git"
        }
        target.extensions.add("rachelDefaults", defaults)
        target.configureFrameworkPublication(defaults, root)
        if (localProperties.harmony) {
            val script = target.providers.fileContents(target.layout.projectDirectory.file("build.gradle.kts")).asText.orNull
            val harmonyModule = script != null && declaresHarmonyTarget(script)
            if (harmonyModule) {
                // KGP captures its diagnostic options before configuring the Kotlin DSL.
                val property = "kotlin.suppressGradlePluginWarnings"
                val warnings = target.findProperty(property)?.toString().orEmpty().split(',').filter(String::isNotBlank)
                target.extensions.extraProperties.set(property, (warnings + "UnusedSourceSetsWarning").distinct().joinToString(","))
            }
            val harmonyApplication = harmonyModule && target.layout.projectDirectory.dir("hap/entry").asFile.isDirectory
            target.configureRepositoryHarmonyTasks(root, harmonyModule, harmonyApplication, defaults.harmony)
            if (harmonyApplication) {
                target.configureRepositoryHarmonyDistribution(root, "[HarmonyOS]${app.displayName}${configuration.versionName}.hap")
            }
        }
        val directory = target.objects.directoryProperty().fileValue(root).get()
        target.extensions.add("repositoryConfiguration", Constants(target, directory, configuration, defaults))
        target.extensions.add("localProperties", localProperties)
        target.registerUpstreamSources(root, nativeWorkspace)
        target.configureRepositoryTests()
        if (target.path == ":") GeneratedBuildSources.aggregate(target)
    }
}
