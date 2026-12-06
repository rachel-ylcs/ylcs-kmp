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
val composeSource = gradle.includedBuilds.find { it.name == "compose-ui" }
if (providers.gradleProperty("rachel.adaptation.publish").orNull == "true" && sourceBuild != null && composeSource != null) {
    val staging = generation.resolve("build/kar-host")
    val karRepository = staging.resolve("repository")
    @Suppress("UNCHECKED_CAST")
    val generic = gradle.extensions.extraProperties.get("rachel.native.genericMavenPorts") as Map<String, List<String>>
    val releaseVersion = gradle.extensions.extraProperties.get("rachel.adaptation.native.version") as String
    val collect = tasks.register<Sync>("collectHostKarRepository") {
        dependsOn(sourceBuild.task(":publishKotlinMultiplatformPublicationToAdaptationReleaseRepository"))
        dependsOn(sourceBuild.task(":skiko-skottie:publishKotlinMultiplatformPublicationToAdaptationReleaseRepository"))
        dependsOn(composeSource.task(":publishNativeRelease"))
        from(staging.resolve("compose"), staging.resolve("skiko"))
        for ((coordinate, route) in generic) {
            if (HostManager.host.name !in route.drop(1)) continue
            val (group, artifact) = coordinate.split(':')
            val projectPath = gradle.extensions.extraProperties.get("rachel.adaptation.path.$coordinate") as String
            dependsOn("$projectPath:publishKotlinMultiplatformPublicationToAdaptationReleaseRepository")
            from(staging.resolve("generic")) {
                include("love/yinlin/adaptation/native/${group.replace('.', '/')}/$artifact/$releaseVersion/**")
            }
        }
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
        property("version", releaseVersion)
        property("sha256", gradle.extensions.extraProperties.get("rachel.adaptation.native.sha256") as String)
        val coordinates = modules.entries.map { (artifact, value) ->
            val module = value as Map<*, *>
            val group = module["upstreamGroup"] ?: "org.jetbrains.compose.${module["family"] ?: "ui"}"
            "love.yinlin.adaptation.native.$group:$artifact"
        } + listOf("love.yinlin.adaptation.native.org.jetbrains.skiko:skiko", "love.yinlin.adaptation.native.org.jetbrains.skiko:skiko-skottie")
        property("modules", (coordinates + generic.keys.map { "love.yinlin.adaptation.native.$it" }).sorted().joinToString(","))
        for ((coordinate, route) in generic) {
            property("targets.love.yinlin.adaptation.native.$coordinate", route.drop(1).sorted().joinToString(","))
        }
    }
}

val repositoryBuildLogic = gradle.includedBuilds.single { it.projectDir.canonicalFile == nativeDirectory.dir("../build-logic").asFile.canonicalFile }
tasks.register("prepareSources") {
    group = "native setup"
    dependsOn(repositoryBuildLogic.task(":repository-conventions:prepareNativeSources"))
}
