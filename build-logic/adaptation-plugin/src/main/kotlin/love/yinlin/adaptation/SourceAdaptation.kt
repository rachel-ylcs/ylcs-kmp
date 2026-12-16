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
import org.jetbrains.kotlin.konan.target.HostManager
import org.jetbrains.dokka.gradle.DokkaExtension
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

@OptIn(ExperimentalKotlinGradlePluginApi::class)
internal fun Project.configureSourceAdaptation(adaptation: Adaptation, coordinate: String, upstreamVersion: String, targets: Set<String>, output: File) {
    val [upstreamGroup, artifact] = coordinate.split(':')
    val supported = setOf("mingw_x64", "linux_x64", "macos_arm64", "ohos_arm64")
    require(targets.all { it in supported }) { "Unsupported adaptation targets for $coordinate: ${targets - supported}" }
    require("ohos_arm64" !in targets || targets.size == 1) { "Build the OpenHarmony adaptation in its isolated Kotlin toolchain" }
    group = "love.yinlin.adaptation.${if ("ohos_arm64" in targets) "harmony" else "native"}.$upstreamGroup"
    val nativeRelease = "ohos_arm64" !in targets && providers.gradleProperty("rachel.adaptation.publish").orNull == "true"
    val releaseVersion = if (nativeRelease) gradle.extensions.extraProperties.get("rachel.adaptation.native.version") as String else upstreamVersion
    version = releaseVersion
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
        kotlin.compilerOptions.optIn.addAll(providers.provider { adaptation.optIns.toList() })
        val common = kotlin.sourceSets.getByName("commonMain")
        configureUpstreamDependencies(common.apiConfigurationName, "$coordinate:$upstreamVersion")
        val native = kotlin.sourceSets.maybeCreate("nativeMain").apply { dependsOn(kotlin.sourceSets.getByName("commonMain")) }
        val shared = if (adaptation.directory.resolve("src/adaptationMain").walkTopDown().any(File::isFile)) {
            kotlin.sourceSets.maybeCreate("adaptationMain").apply { dependsOn(native) }
        } else native
        if ("ohos_arm64" in targets) kotlin.sourceSets.getByName("harmonyMain").dependsOn(shared)
        else {
            val desktop = kotlin.sourceSets.maybeCreate("nativeDesktopMain").apply { dependsOn(shared) }
            if ("mingw_x64" in targets) kotlin.mingwX64(if (nativeRelease) "mingwX64" else "windows").compilations.getByName("main").defaultSourceSet.dependsOn(desktop)
            if ("linux_x64" in targets) kotlin.linuxX64(if (nativeRelease) "linuxX64" else "linux").compilations.getByName("main").defaultSourceSet.dependsOn(desktop)
            if ("macos_arm64" in targets) kotlin.macosArm64(if (nativeRelease) "macosArm64" else "macos").compilations.getByName("main").defaultSourceSet.dependsOn(desktop)
        }
        kotlin.sourceSets.configureEach {
            val source = if (nativeRelease) when (name) {
                "mingwX64Main" -> "windowsMain"
                "linuxX64Main" -> "linuxMain"
                "macosArm64Main" -> "macosMain"
                else -> name
            } else name
            if (source.endsWith("Main")) {
                if (source != name) this.kotlin.srcDir(adaptation.directory.resolve("src/$source/kotlin"))
                val upstreamFolders = generatedUpstream.map { directory ->
                    (adaptation.sourceFolders[source] ?: listOf(source)).map { directory.dir(it).asFile }
                }
                this.kotlin.srcDirs(files(upstreamFolders).builtBy(prepare))
            }
        }
        kotlin.targets.withType(KotlinNativeTarget::class.java).configureEach {
            val platformSource = when (konanTarget.name) {
                "mingw_x64" -> "windowsMain"
                "linux_x64" -> "linuxMain"
                "macos_arm64" -> "macosMain"
                else -> "harmonyMain"
            }
            val layers = if (platformSource == "harmonyMain") listOf("nativeMain", "adaptationMain", platformSource)
            else listOf("nativeMain", "adaptationMain", "nativeDesktopMain", platformSource)
            val definitions = layers.flatMap { source ->
                adaptation.directory.resolve("src/$source/cinterop").listFiles().orEmpty()
                    .filter { it.isFile && it.extension == "def" }.sortedBy(File::getName)
            }.associateBy { it.nameWithoutExtension }
            compilations.getByName("main").apply {
                compileTaskProvider.configure { compilerOptions.moduleName.set(coordinate) }
                for ((name, definition) in definitions) {
                    cinterops.maybeCreate(name).apply {
                        definitionFile.fileValue(definition)
                        includeDirs(definition.parentFile)
                    }
                }
            }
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
        if (nativeRelease && HostManager.host.name in targets) {
            configureNativeRelease(coordinate, upstreamVersion, targets, releaseVersion)
        }
    }
    afterEvaluate {
        val platform = if ("ohos_arm64" in targets) "harmony" else "native"
        check(adaptation.coordinate == coordinate && platform in adaptation.platforms) {
            "Expected $coordinate for $platform in ${adaptation.directory.resolve("build.gradle.kts")}"
        }
        check(adaptation.declaredVersion == null || adaptation.declaredVersion == upstreamVersion) {
            "The upstream library alias for $coordinate must select $upstreamVersion, found ${adaptation.declaredVersion}"
        }
    }
}

private fun Project.configureNativeRelease(coordinate: String, upstreamVersion: String, targets: Set<String>, releaseVersion: String) {
    val docsHost = if ("macos_arm64" in targets) "macos_arm64" else targets.sorted().first()
    val docs = if (HostManager.host.name == docsHost) {
        pluginManager.apply("org.jetbrains.dokka")
        val html = extensions.getByType<DokkaExtension>().dokkaPublications.named("html")
        tasks.register<Jar>("nativeJavadocJar") {
            archiveClassifier.set("javadoc")
            dependsOn("dokkaGeneratePublicationHtml")
            from(html.flatMap { it.outputDirectory })
        }
    } else null
    val upstreamPom = configurations.detachedConfiguration(dependencies.create("$coordinate:$upstreamVersion@pom")).apply {
        isTransitive = false
        resolutionStrategy.useGlobalDependencySubstitutionRules.set(false)
    }
    val publishing = extensions.getByType<PublishingExtension>()
    val generation = gradle.extensions.extraProperties.get("love.yinlin.nativeCompose.generation") as File
    publishing.repositories.maven {
        name = "AdaptationRelease"
        url = uri(generation.resolve("build/kar-host/generic"))
    }
    publishing.publications.withType(MavenPublication::class.java).matching { it.name == "kotlinMultiplatform" }.configureEach {
        version = releaseVersion
        docs?.let { artifact(it) }
        pom {
            name.set("Rachel Native ${coordinate.substringAfter(':')}")
            description.set("Kotlin/Native desktop adaptation of $coordinate")
            url.set("https://github.com/rachel-ylcs/ylcs-kmp")
            withXml {
                val parser = DocumentBuilderFactory.newInstance().apply {
                    setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                    setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
                    setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
                }
                val original = parser.newDocumentBuilder().parse(upstreamPom.singleFile)
                original.getElementsByTagName("licenses").item(0)?.let { licenses ->
                    val destination = asElement()
                    destination.appendChild(destination.ownerDocument.importNode(licenses, true))
                }
            }
        }
    }
}
