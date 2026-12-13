package love.yinlin.repository.openharmony

import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.TaskProvider
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import java.io.ByteArrayOutputStream
import java.util.zip.ZipFile
import javax.inject.Inject

@DisableCachingByDefault(because = "Installs a Harmony application on a device")
abstract class RunHarmonyHap @Inject constructor(private val process: ExecOperations) : DefaultTask() {
    @get:InputFile abstract val hdc: RegularFileProperty
    @get:Optional @get:Input abstract val target: Property<String>
    @get:InputFile abstract val signedHap: RegularFileProperty

    @TaskAction
    fun run() {
        val device = selectDevice()
        val architecture = hdcOutput(listOf("-t", device, "shell", "uname", "-m"))
        check(architecture in setOf("aarch64", "arm64")) { "HAP requires an ARM64 device, but $device reports $architecture" }

        val hap = signedHap.get().asFile
        val bundle = ZipFile(hap).use { zip ->
            val entry = checkNotNull(zip.getEntry("module.json")) { "The signed HAP is missing its module manifest" }
            val manifest = zip.getInputStream(entry).bufferedReader().use { JsonSlurper().parse(it) as Map<*, *> }
            (manifest["app"] as Map<*, *>)["bundleName"] as String
        }
        val install = hdcOutput(listOf("-t", device, "install", "-r", hap.absolutePath))
        check("install bundle successfully" in install) { "Could not install the HAP on $device. $install" }
        hdcOutput(listOf("-t", device, "shell", "aa", "force-stop", bundle))
        val start = hdcOutput(listOf("-t", device, "shell", "aa", "start", "-a", "EntryAbility", "-b", bundle, "-m", "entry"))
        check("start ability successfully" in start) { "Could not start $bundle on $device. $start" }
        logger.lifecycle("Started $bundle on $device")
    }

    private fun selectDevice(): String {
        val configured = target.orNull?.trim()?.takeIf(String::isNotEmpty)
        var listing = hdcOutput(listOf("list", "targets", "-v"))
        var online = onlineTargets(listing)
        if (configured != null) {
            if (configured !in online && ':' in configured) {
                hdcOutput(listOf("tconn", configured))
                listing = hdcOutput(listOf("list", "targets", "-v"))
                online = onlineTargets(listing)
            }
            check(configured in online) {
                "Harmony device '$configured' is not online. Start or connect it in DevEco and check hdc list targets -v.\n$listing"
            }
            return configured
        }
        check(online.isNotEmpty()) { "No online Harmony device. Start or connect one in DevEco, then check hdc list targets -v.\n$listing" }
        check(online.size == 1) {
            "Multiple Harmony devices are online: ${online.joinToString()}. Set repository.rachel.harmony.deviceTarget or pass -Pharmony.target."
        }
        return online.single()
    }

    private fun onlineTargets(listing: String): Set<String> = listing.lineSequence().mapNotNull { line ->
        val columns = line.trim().split(Regex("\\s+"), limit = 4)
        if (columns.getOrNull(2) in setOf("Connected", "Ready") && columns.getOrNull(1) in setOf("TCP", "USB")) columns[0]
        else null
    }.toSet()

    private fun hdcOutput(args: List<String>): String {
        val result = ByteArrayOutputStream()
        val execution = process.exec {
            commandLine(listOf(hdc.get().asFile.absolutePath) + args)
            isIgnoreExitValue = true
            standardOutput = result
            errorOutput = result
        }
        val output = result.toString(Charsets.UTF_8).trim()
        check(execution.exitValue == 0) { "hdc ${args.joinToString(" ")} failed. $output" }
        return output
    }
}

fun RunHarmonyHap.configureRunHarmonyHap(owner: Project, sign: TaskProvider<SignHarmonyHap>) {
    val tools = sign.flatMap { it.sdkManifest }.map { it.asFile.parentFile.parentFile.resolve("toolchains") }
    hdc.fileProvider(tools.map { it.resolve("hdc$harmonyExe") })
    target.set(owner.providers.gradleProperty("harmony.target"))
    signedHap.set(sign.flatMap { it.signedHap })
}
