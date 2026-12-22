package love.yinlin.adaptation

import org.gradle.api.IsolatedAction
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.initialization.Settings
import java.io.File
import java.security.MessageDigest
import java.util.Properties

@Suppress("UnstableApiUsage")
class HarmonyBridgeSettingsPlugin : Plugin<Settings> {
    override fun apply(settings: Settings) {
        settings.pluginManager.apply(AdaptationSettingsPlugin::class.java)
        val compatibility = Properties().apply {
            checkNotNull(resource("/rachel-harmony-toolchain.properties")) { "Missing OpenHarmony toolchain compatibility metadata" }.use(::load)
        }
        val kotlin = compatibility.getProperty("kotlin")
        settings.pluginManagement.plugins {
            val rachel = compatibility.getProperty("rachel")
            id("love.yinlin.harmony-bridge").version(rachel)
            id("love.yinlin.adaptation").version(rachel)
            id("org.jetbrains.kotlin.multiplatform").version(kotlin)
        }
        val local = Properties()
        val propertyFile = settings.layout.settingsDirectory.file("local.properties")
        settings.providers.fileContents(propertyFile).asBytes.orNull?.inputStream()?.use(local::load)
        val platform = System.getProperty("os.name").lowercase()
        val host = if (platform.startsWith("windows")) "windows-x64" else "linux-x64"
        val architecture = System.getProperty("os.arch").lowercase()
        val supported = (platform.startsWith("windows") || platform.startsWith("linux")) && architecture in setOf("amd64", "x86_64")
        val flag = settings.providers.gradleProperty("rachel.harmony").orNull ?: local.getProperty("rachel.harmony")
        val enabled = supported && !flag?.trim().equals("false", ignoreCase = true)
        val extras = settings.gradle.extensions.extraProperties
        extras.set("rachel.harmony.isolated", true)
        extras.set("rachel.harmony.enabled", enabled)
        if (!enabled) return

        val identity = "$kotlin\n$host\n${compatibility.getProperty("patch.sha256")}".encodeToByteArray()
        val generation = MessageDigest.getInstance("SHA-256").digest(identity).take(12).joinToString("") { "%02x".format(it) }
        val vendor = settings.settingsDir.resolve("vendor/open-harmony")
        val workspace = local.getProperty("harmony.toolchain.dir")?.let(settings.settingsDir::resolve)?.canonicalFile
            ?: vendor.resolve("g/$generation")
        val dataName = if (host == "linux-x64") "konan-data-linux-x64" else "konan-data"
        val konanData = local.getProperty("harmony.konan.data.dir")?.let(settings.settingsDir::resolve)?.canonicalFile
            ?: vendor.resolve(dataName)
        val nativeUtils = workspace.resolve("kotlin-native-utils.jar")
        val distribution = workspace.resolve("dist")
        check(workspace.resolve(".toolchain-ready").isFile && nativeUtils.isFile &&
            distribution.resolve("klib/platform/ohos_arm64").isDirectory && konanData.resolve("dependencies").isDirectory) {
            "Prepare the Rachel Kotlin $kotlin OpenHarmony toolchain for $host. Expected $workspace and $konanData. " +
                "Set harmony.toolchain.dir and harmony.konan.data.dir in local.properties for an existing installation."
        }
        val compiler = Properties().apply { distribution.resolve("konan/konan.properties").inputStream().use(::load) }
        check(compiler.getProperty("compilerVersion") == kotlin) { "Expected Rachel's Kotlin $kotlin OpenHarmony compiler at $workspace" }
        val ports = compatibility.stringPropertyNames().filter { it.startsWith("maven.") }.associate { key ->
            val (version, coordinate) = compatibility.getProperty(key).split(' ', limit = 2)
            key.removePrefix("maven.") to (version to coordinate)
        }
        extras.set("rachel.harmony.kotlin", kotlin)
        extras.set("rachel.harmony.workspace", workspace)
        extras.set("rachel.harmony.konanData", konanData)
        extras.set("rachel.harmony.mavenPorts", ports)
        extras.set("rachel.adaptation.harmony.version", compatibility.getProperty("release"))
        settings.gradle.lifecycle.beforeProject(ConfigureOpenHarmonyCompiler(distribution, nativeUtils))
    }

    private fun resource(path: String) = javaClass.getResourceAsStream(path)
}

private class ConfigureOpenHarmonyCompiler(private val distribution: File, private val nativeUtils: File) : IsolatedAction<Project> {
    override fun execute(target: Project) {
        target.extensions.extraProperties.set("kotlin.native.home", distribution.absolutePath)
        val script = target.buildscript
        script.configurations.named("classpath").configure {
            exclude(mapOf("group" to "org.jetbrains.kotlin", "module" to "kotlin-native-utils"))
            exclude(mapOf("group" to "org.jetbrains.kotlin", "module" to "kotlin-konan-targets"))
        }
        script.dependencies.add("classpath", target.files(nativeUtils))
    }
}
