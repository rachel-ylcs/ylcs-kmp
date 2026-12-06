package love.yinlin.repository.openharmony

import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.TaskProvider
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import java.io.ByteArrayOutputStream
import javax.inject.Inject

@DisableCachingByDefault(because = "Installs an OpenHarmony application on a device")
abstract class RunHarmonyHap @Inject constructor(private val process: ExecOperations) : DefaultTask() {
    @get:InputFile abstract val hdc: RegularFileProperty
    @get:Internal abstract val sdkLibraries: DirectoryProperty
    @get:Input abstract val target: Property<String>
    @get:InputFile abstract val inputHap: RegularFileProperty
    @get:Internal abstract val signedHap: RegularFileProperty
    @get:InputFile abstract val appManifest: RegularFileProperty

    @TaskAction
    fun run() {
        check(remote("shell", "uname", "-m") in setOf("aarch64", "arm64")) { "Set -Pharmony.target to an ARM64 emulator" }
        val udidOutput = remote("shell", "bm", "get", "--udid")
        val udid = checkNotNull(Regex("""\b[0-9a-fA-F]{64}\b""").find(udidOutput)) { "The emulator did not return a UDID" }.value
        val manifest = JsonSlurper().parse(appManifest.get().asFile) as Map<*, *>
        val bundle = (manifest["app"] as Map<*, *>)["bundleName"] as String
        val signed = signedHap.get().asFile
        HarmonyEmulatorSigning.sign(process, sdkLibraries.get().asFile, bundle, udid, inputHap.get().asFile, signed)
        val install = remote("install", "-r", signed.absolutePath)
        check("install bundle successfully" in install) { install }
        remote("shell", "aa", "force-stop", bundle)
        val start = remote("shell", "aa", "start", "-a", "EntryAbility", "-b", bundle, "-m", "entry")
        check("start ability successfully" in start) { start }
    }

    private fun remote(vararg args: String): String {
        val result = ByteArrayOutputStream()
        process.exec {
            commandLine(listOf(hdc.get().asFile.absolutePath, "-t", target.get()) + args)
            standardOutput = result
        }
        return result.toString(Charsets.UTF_8).trim()
    }
}

fun RunHarmonyHap.configureRunHarmonyHap(owner: Project, assemble: TaskProvider<BuildHarmonyHap>, sources: Provider<Directory>, mode: String) {
    val tools = assemble.flatMap { it.sdkManifest }.map { it.asFile.parentFile.parentFile.resolve("toolchains") }
    hdc.fileProvider(tools.map { it.resolve("hdc$harmonyExe") })
    sdkLibraries.fileProvider(tools.map { it.resolve("lib") })
    target.set(owner.providers.gradleProperty("harmony.target"))
    inputHap.set(assemble.flatMap { it.outputHap })
    signedHap.set(owner.layout.buildDirectory.file("hap/$mode/${owner.name}-emulator.hap"))
    appManifest.set(sources.map { it.file("AppScope/app.json5") })
}
