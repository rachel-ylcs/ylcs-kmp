package love.yinlin.adaptation

import org.gradle.api.Project
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.jvm.tasks.Jar
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinPublicationFormat
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import java.io.File

internal fun Project.configureSourceAdaptation(adaptation: Adaptation, coordinate: String, upstreamVersion: String, targets: Set<String>, output: File) {
    val (upstreamGroup, artifact) = coordinate.split(':')
    val supported = setOf("mingw_x64", "linux_x64", "macos_arm64", "ohos_arm64")
    require(targets.all { it in supported }) { "Unsupported adaptation targets for $coordinate: ${targets - supported}" }
    require("ohos_arm64" !in targets || targets.size == 1) { "Build the OpenHarmony adaptation in its isolated Kotlin toolchain" }
    group = "love.yinlin.adaptation.${if ("ohos_arm64" in targets) "harmony" else "native"}.$upstreamGroup"
    version = upstreamVersion
    layout.buildDirectory.fileValue(output)
    val upstreamSources = configurations.create("adaptationUpstreamSources") {
        isCanBeConsumed = false
        isTransitive = false
        defaultDependencies { add(project.dependencies.create(adaptation.sourcesArtifact ?: "$coordinate:$upstreamVersion:sources@jar")) }
    }
    val patchSets = if ("ohos_arm64" in targets) listOf("common", "harmony") else listOf("common", "native")
    val generatedUpstream = layout.buildDirectory.dir("upstream")
    val prepare = tasks.register<PrepareAdaptationSources>("prepareAdaptationSources") {
        upstream.from(upstreamSources)
        upstreamModule.set(coordinate)
        this.upstreamVersion.set(upstreamVersion)
        patches.from(patchSets.map { platform -> fileTree(adaptation.directory.resolve("patch/$platform")) { include("*.patch") } })
        patchOrder.set(patchSets)
        outputDirectory.set(generatedUpstream)
        provenance.set(layout.buildDirectory.file("provenance.properties"))
    }

    pluginManager.apply(if ("ohos_arm64" in targets) "love.yinlin.harmony-bridge" else "love.yinlin.native-bridge")
    if (providers.gradleProperty("rachel.dokka").orNull == "true") pluginManager.apply("org.jetbrains.dokka")
    pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
        tasks.maybeCreate("prepareKotlinIdeaImport").dependsOn(prepare)
        pluginManager.apply("maven-publish")
        val kotlin = extensions.getByType<KotlinMultiplatformExtension>()
        val common = kotlin.sourceSets.getByName("commonMain")
        configureUpstreamDependencies(common.apiConfigurationName, "$coordinate:$upstreamVersion")
        val native = kotlin.sourceSets.maybeCreate("nativeMain").apply { dependsOn(kotlin.sourceSets.getByName("commonMain")) }
        if ("ohos_arm64" in targets) kotlin.sourceSets.getByName("harmonyMain").dependsOn(native)
        else {
            val desktop = kotlin.sourceSets.maybeCreate("nativeDesktopMain").apply { dependsOn(native) }
            if ("mingw_x64" in targets) kotlin.mingwX64("windows").compilations.getByName("main").defaultSourceSet.dependsOn(desktop)
            if ("linux_x64" in targets) kotlin.linuxX64("linux").compilations.getByName("main").defaultSourceSet.dependsOn(desktop)
            if ("macos_arm64" in targets) kotlin.macosArm64("macos").compilations.getByName("main").defaultSourceSet.dependsOn(desktop)
        }
        kotlin.sourceSets.configureEach {
            val source = name
            if (source.endsWith("Main")) {
                val upstreamFolders = generatedUpstream.map { directory ->
                    (adaptation.sourceFolders[source] ?: listOf(source)).map { directory.dir(it).asFile }
                }
                this.kotlin.srcDirs(files(upstreamFolders).builtBy(prepare))
            }
        }
        kotlin.targets.withType(KotlinNativeTarget::class.java).configureEach {
            compilations.getByName("main").compileTaskProvider.configure { compilerOptions.moduleName.set(coordinate) }
        }
        kotlin.publishing.publicationFormat.set(KotlinPublicationFormat.KOTLIN_ARCHIVE)
        tasks.withType(Jar::class.java).matching { it.name.endsWith("SourcesJar", ignoreCase = true) }.configureEach {
            from(prepare.flatMap { it.provenance }) { into("META-INF/provenance") }
            from(prepare.flatMap { it.outputDirectory }) {
                include("LICENSE*", "NOTICE*", "COPYING*", "META-INF/**/LICENSE*", "META-INF/**/NOTICE*", "META-INF/**/COPYING*")
                into("META-INF/upstream")
            }
        }
        extensions.getByType<PublishingExtension>().publications.withType(MavenPublication::class.java).configureEach {
            if (name == "kotlinMultiplatform") artifactId = artifact
        }
    }
    afterEvaluate {
        val platform = if ("ohos_arm64" in targets) "harmony" else "native"
        check(adaptation.coordinate == coordinate && platform in adaptation.platforms) {
            "Expected $coordinate for $platform in ${adaptation.directory.resolve("build.gradle.kts")}"
        }
    }
}
