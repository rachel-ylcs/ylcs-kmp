import love.yinlin.adaptation.adaptationProjectPath
import java.util.Properties

pluginManagement {
    includeBuild("../..")
    repositories {
        mavenCentral()
        google()
        gradlePluginPortal()
    }
}

plugins { id("love.yinlin.adaptation.settings") }

val repositoryRoot = settingsDir.resolve("../../..").canonicalFile
val platform = providers.gradleProperty("kar.platform").get()
val role = providers.gradleProperty("kar.role").get()
val run = providers.gradleProperty("kar.run").get()
require(platform in setOf("native", "harmony")) { "Set -Pkar.platform=native or harmony" }
require(role in setOf("producer", "consumer", "release")) { "Set -Pkar.role=producer, consumer or release" }
require(run.matches(Regex("[a-zA-Z0-9][a-zA-Z0-9_-]*"))) { "Use a simple identifier for -Pkar.run" }

val catalog = repositoryRoot.resolve("libs.versions.toml")
val versions = catalog.readText()
fun version(key: String): String = checkNotNull(Regex("""(?m)^$key\s*=\s*"([^"]+)"\s*$""").find(versions)) {
    "Cannot read $key from $catalog"
}.groupValues[1]

val upstream = "org.example.karprobe:probe:1.0"
val localUpstream = "org.example.karprobe:local-probe"
val localProject = adaptationProjectPath(localUpstream)
val group = "love.yinlin.adaptation.$platform.org.example.karprobe"
apply(from = repositoryRoot.resolve("build-logic/gradle/adaptation-publications.settings.gradle.kts"))
val publication = "$group:probe:${gradle.extensions.extraProperties.get("rachel.adaptation.$platform.version")}"
val workspace = repositoryRoot.resolve("vendor/kar-verification/$run/$platform")
val mavenRepository = workspace.resolve("repository")
val unportedRepository = workspace.resolve("unported")
val releaseRepository = if (role == "release") {
    val path = providers.gradleProperty("kar.releaseRepository").get()
    val repository = repositoryRoot.resolve(path).canonicalFile
    val verified = Properties().apply { repository.resolve("verified-kar.properties").inputStream().use(::load) }
    val targets = if (platform == "native") setOf("mingw_x64", "linux_x64", "macos_arm64") else setOf("ohos_arm64")
    require(verified.getProperty("targets").split(',').toSet() == targets) { "Incomplete verified archive repository: $repository" }
    repository
}
else null
val frameworkRepository = if (role == "release" && platform == "harmony") {
    val path = providers.gradleProperty("kar.frameworkRepository").orNull
    requireNotNull(path) { "Set -Pkar.frameworkRepository to the assembled framework Maven repository" }
    repositoryRoot.resolve(path).canonicalFile.also {
        require(it.isDirectory) { "Missing assembled framework Maven repository: $it" }
    }
}
else null
val extras = gradle.extensions.extraProperties
extras.set("kar.platform", platform)
extras.set("kar.kotlin", version("kotlin"))
extras.set("kar.dokka", version("dokka"))
extras.set("kar.workspace", workspace)
extras.set("kar.upstream", upstream)
extras.set("kar.localUpstream", localUpstream)
extras.set("kar.localProject", localProject)
extras.set("kar.publication", publication)
extras.set("kar.repository", mavenRepository)
extras.set("kar.unportedRepository", unportedRepository)
extras.set("kar.cmp", version("cmp"))
if (releaseRepository != null) extras.set("kar.releaseRepository", releaseRepository)

if (platform == "harmony") {
    apply(from = repositoryRoot.resolve("open-harmony/gradle/toolchain.settings.gradle.kts"))
    check(extras.get("rachel.harmony.enabled") == true) { "Enable rachel.harmony to run the KAR probe" }
    val distribution = extras.get("rachel.harmony.workspace") as File
    check(distribution.resolve(".toolchain-ready").isFile && distribution.resolve("kotlin-native-utils.jar").isFile) {
        "Prepare the current OpenHarmony Kotlin toolchain before running the KAR probe"
    }
    extras.set("rachel.harmony.modules", emptyMap<String, String>())
}

dependencyResolutionManagement {
    if (role == "consumer") versionCatalogs.create("libs") { from(files("upstream-probe/libs.versions.toml")) }
    repositories {
        if (releaseRepository != null) {
            exclusiveContent {
                forRepository {
                    maven {
                        url = uri(releaseRepository)
                        metadataSources { gradleMetadata() }
                    }
                }
                filter { includeGroupByRegex("love\\.yinlin\\.adaptation\\.$platform\\..+") }
            }
            if (frameworkRepository != null) {
                exclusiveContent {
                    forRepository {
                        maven {
                            url = uri(frameworkRepository)
                            metadataSources { gradleMetadata() }
                        }
                    }
                    filter {
                        includeModule("love.yinlin.platform.native.harmony", "core")
                        includeModule("love.yinlin", "runtime")
                    }
                }
            }
            google()
        }
        if (role == "consumer") {
            exclusiveContent {
                forRepository {
                    maven {
                        url = uri(mavenRepository)
                        metadataSources { gradleMetadata() }
                    }
                }
                filter { includeModule(group, "probe") }
            }
            exclusiveContent {
                forRepository {
                    maven { url = uri(unportedRepository) }
                }
                filter { includeModule("org.example.karprobe", "local-probe") }
            }
        }
        mavenCentral {
            content { excludeGroup("org.example.karprobe") }
        }
    }
}

rootProject.name = "kar-$platform-$role"
val verification = repositoryRoot.resolve(if (platform == "harmony") "open-harmony/verification" else "native-compose/verification")
val modules = when (role) {
    "producer" -> listOf("maven-producer")
    "consumer" -> listOf("global-consumer", "dokka-producer")
    else -> listOf("global-consumer")
}
for (module in modules) {
    include(module)
    project(":$module").apply {
        projectDir = if (role == "release") settingsDir.resolve(module) else verification.resolve(module)
        val script = if (role == "release") "release.gradle.kts" else "build.gradle.kts"
        val sharedScript = settingsDir.resolve("$module/$script")
        if (sharedScript.isFile) buildFileName = sharedScript.relativeTo(projectDir).path
    }
}
if (role == "consumer") {
    adaptations.generatedDirectory(workspace.resolve("adaptations").path)
    adaptations.directory(verification.resolve("local-producer").path, "upstream-probe/libs.versions.toml")
}
