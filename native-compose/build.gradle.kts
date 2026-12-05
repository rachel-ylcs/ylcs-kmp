import groovy.json.JsonSlurper
import org.jetbrains.kotlin.konan.target.HostManager

plugins { idea }

val nativeDirectory = layout.projectDirectory
val generation = gradle.extensions.extraProperties.get("love.yinlin.nativeCompose.generation") as File
layout.buildDirectory.set(generation.resolve("build/native-compose"))
tasks.configureEach { inputs.property("rachel.native.generation", generation.name) }
val compose = JsonSlurper().parse(generation.resolve("metadata/compose.json")) as Map<*, *>
val modules = compose["modules"] as Map<*, *>
idea.module {
    // Included builds provide their own source roots inside vendor.
    excludeDirs.addAll(files(".gradle", ".kotlin").files)
}
val sourceBuild = gradle.includedBuilds.find { it.name == "skiko" }
val hostPublication = when (HostManager.host.name) {
    "mingw_x64" -> "MingwX64"
    "linux_x64" -> "LinuxX64"
    "macos_arm64" -> "MacosArm64"
    else -> null
}
val hostTarget = when (HostManager.host.name) {
    "mingw_x64" -> "windows"
    "linux_x64" -> "linux"
    "macos_arm64" -> "macos"
    else -> null
}
val composeSource = gradle.includedBuilds.find { it.name == "compose-ui" }
if (sourceBuild != null && composeSource != null && hostTarget != null) {
    tasks.register("testHost") {
        group = "verification"
        description = "Run all maintained Native library regressions for this host"
        val skikoTarget = when (hostTarget) {
            "windows" -> "mingwX64"
            "linux" -> "linuxX64"
            else -> "macosArm64"
        }
        dependsOn(sourceBuild.task(":${skikoTarget}RegressionTest"))
        for ((artifact, value) in modules) {
            val module = value as Map<*, *>
            val group = module["upstreamGroup"] ?: "org.jetbrains.compose.${module["family"] ?: "ui"}"
            val sources = nativeDirectory.dir("../ylcs-adaptation/$group.$artifact/src")
            val tests = fileTree(sources) { include("nativeTest/**/*.kt", "${hostTarget}Test/**/*.kt") }
            if (!tests.isEmpty) dependsOn(composeSource.task(":$artifact:${hostTarget}Test"))
        }
    }
}
if (sourceBuild != null && hostPublication != null) {
    tasks.register<Copy>("publishSkikoToVerificationRepository") {
        group = "publishing"
        dependsOn(sourceBuild.task(":publishKotlinMultiplatformPublicationToBuildRepoRepository"))
        dependsOn(sourceBuild.task(":publish${hostPublication}PublicationToBuildRepoRepository"))
        dependsOn(sourceBuild.task(":skiko-skottie:publishKotlinMultiplatformPublicationToBuildRepoRepository"))
        dependsOn(sourceBuild.task(":skiko-skottie:publish${hostPublication}PublicationToBuildRepoRepository"))
        from(sourceBuild.projectDir.resolve("build/repo"))
        into(layout.buildDirectory.dir("repository"))
    }
}

composeSource?.let { source ->
    tasks.register("publishComposeUiToVerificationRepository") {
        group = "publishing"
        dependsOn(source.task(":publishAllHostToVerificationRepository"))
    }
}

tasks.register<Sync>("publishHost") {
    group = "publishing"
    description = "Publish all owned host KLIBs to one local verification repository"
    dependsOn("publishSkikoToVerificationRepository", "publishComposeUiToVerificationRepository")
    from(layout.buildDirectory.dir("repository"))
    from(generation.resolve("build/compose-ui/repository")) {
        val groups = modules.values.map { (it as Map<*, *>)["group"] ?: compose["group"] }.toSet()
        include(groups.map { "${it.toString().replace('.', '/')}/**" })
    }
    into(generation.resolve("build/repository"))
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

if (providers.gradleProperty("rachel.adaptation.publish").orNull == "true" && sourceBuild != null && composeSource != null) {
    val staging = generation.resolve("build/kar-host")
    val karRepository = staging.resolve("repository")
    val collect = tasks.register<Sync>("collectHostKarRepository") {
        dependsOn(sourceBuild.task(":publishKotlinMultiplatformPublicationToAdaptationReleaseRepository"))
        dependsOn(sourceBuild.task(":skiko-skottie:publishKotlinMultiplatformPublicationToAdaptationReleaseRepository"))
        dependsOn(composeSource.task(":publishAllHostToVerificationRepository"))
        from(staging.resolve("compose"), staging.resolve("skiko"))
        into(karRepository)
        duplicatesStrategy = DuplicatesStrategy.FAIL
    }
    tasks.register<WriteProperties>("stageNativeRelease") {
        group = "publishing"
        description = "Stage the host's Native KAR fragments for the release assembly"
        dependsOn(collect)
        destinationFile.fileValue(karRepository.resolve("adaptation-release.properties"))
        property("platform", "native")
        property("hostTarget", HostManager.host.name)
        property("version", gradle.extensions.extraProperties.get("rachel.adaptation.native.version") as String)
        property("sha256", gradle.extensions.extraProperties.get("rachel.adaptation.native.sha256") as String)
        val coordinates = modules.entries.map { (artifact, value) ->
            val module = value as Map<*, *>
            val group = module["upstreamGroup"] ?: "org.jetbrains.compose.${module["family"] ?: "ui"}"
            "love.yinlin.adaptation.native.$group:$artifact"
        } + listOf("love.yinlin.adaptation.native.org.jetbrains.skiko:skiko", "love.yinlin.adaptation.native.org.jetbrains.skiko:skiko-skottie")
        property("modules", coordinates.sorted().joinToString(","))
    }
}

val repositoryBuildLogic = gradle.includedBuilds.single { it.projectDir.canonicalFile == nativeDirectory.dir("../build-logic").asFile.canonicalFile }
for ((name, target) in mapOf(
    "prepareSources" to ":repository-conventions:prepareNativeSources",
    "checkSources" to ":repository-conventions:checkNativeSources",
    "verifyHost" to ":repository-conventions:verifyNativeHost",
    "assembleVerificationRepository" to ":repository-conventions:assembleNativeRepository",
)) {
    tasks.register(name) {
        group = if (name == "prepareSources") "native setup" else "verification"
        dependsOn(repositoryBuildLogic.task(target))
    }
}
