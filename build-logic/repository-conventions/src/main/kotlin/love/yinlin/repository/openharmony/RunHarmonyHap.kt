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
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.TaskProvider
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@DisableCachingByDefault(because = "Installs an OpenHarmony application on a device")
abstract class RunHarmonyHap @Inject constructor(private val process: ExecOperations) : DefaultTask() {
    @get:InputFile abstract val hdc: RegularFileProperty
    @get:Internal abstract val sdkLibraries: DirectoryProperty
    @get:Input abstract val target: Property<String>
    @get:Optional @get:InputFile abstract val emulatorLauncher: RegularFileProperty
    @get:InputFile abstract val inputHap: RegularFileProperty
    @get:Optional @get:InputFile abstract val personalSignedHap: RegularFileProperty
    @get:Internal abstract val signedHap: RegularFileProperty
    @get:InputFile abstract val appManifest: RegularFileProperty

    @TaskAction
    fun run() {
        val launcher = emulatorLauncher.orNull?.asFile
        if (launcher != null && !deviceReady()) {
            val command = if (harmonyWindows && launcher.extension.lowercase() in setOf("bat", "cmd")) {
                listOf("cmd.exe", "/d", "/c", launcher.absolutePath)
            } else listOf(launcher.absolutePath)
            ProcessBuilder(command).directory(launcher.parentFile)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            val deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(5)
            while (System.nanoTime() < deadline && !deviceReady()) Thread.sleep(2000)
            check(deviceReady()) { "The configured OpenHarmony emulator did not boot on ${target.get()}" }
        }
        check(remote("shell", "uname", "-m") in setOf("aarch64", "arm64")) { "Set -Pharmony.target to an ARM64 emulator" }
        val manifest = JsonSlurper().parse(appManifest.get().asFile) as Map<*, *>
        val bundle = (manifest["app"] as Map<*, *>)["bundleName"] as String
        val signed = personalSignedHap.orNull?.asFile ?: signedHap.get().asFile.also { hap ->
            val udidOutput = remote("shell", "bm", "get", "--udid")
            val udid = checkNotNull(Regex("""\b[0-9a-fA-F]{64}\b""").find(udidOutput)) { "The emulator did not return a UDID" }.value
            HarmonyEmulatorSigning.sign(process, sdkLibraries.get().asFile, bundle, udid, inputHap.get().asFile, hap)
        }
        val install = remote("install", "-r", signed.absolutePath)
        check("install bundle successfully" in install) { install }
        remote("shell", "aa", "force-stop", bundle)
        val start = remote("shell", "aa", "start", "-a", "EntryAbility", "-b", bundle, "-m", "entry")
        check("start ability successfully" in start) { start }
    }

    private fun deviceReady(): Boolean {
        if (':' in target.get()) hdcOutput(listOf("tconn", target.get()), tolerateFailure = true)
        return hdcOutput(listOf("-t", target.get(), "shell", "param", "get", "bootevent.boot.completed"), tolerateFailure = true) == "true"
    }

    private fun remote(vararg args: String): String = hdcOutput(listOf("-t", target.get()) + args)

    private fun hdcOutput(args: List<String>, tolerateFailure: Boolean = false): String {
        val result = ByteArrayOutputStream()
        val execution = process.exec {
            commandLine(listOf(hdc.get().asFile.absolutePath) + args)
            isIgnoreExitValue = tolerateFailure
            standardOutput = result
        }
        if (execution.exitValue != 0) return ""
        return result.toString(Charsets.UTF_8).trim()
    }
}

fun RunHarmonyHap.configureRunHarmonyHap(owner: Project, assemble: TaskProvider<BuildHarmonyHap>, sources: Provider<Directory>, mode: String) {
    val tools = assemble.flatMap { it.sdkManifest }.map { it.asFile.parentFile.parentFile.resolve("toolchains") }
    hdc.fileProvider(tools.map { it.resolve("hdc$harmonyExe") })
    sdkLibraries.fileProvider(tools.map { it.resolve("lib") })
    target.set(owner.providers.gradleProperty("harmony.target"))
    emulatorLauncher.fileProvider(owner.providers.gradleProperty("harmony.emulatorLauncher").map { File(it) })
    inputHap.set(assemble.flatMap { it.outputHap })
    signedHap.set(owner.layout.buildDirectory.file("hap/$mode/${owner.name}-emulator.hap"))
    appManifest.set(sources.map { it.file("AppScope/app.json5") })
}
