@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.configureOrCreate
import org.jetbrains.kotlin.gradle.plugin.KotlinPublicationFormat
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.archive.AssembleKotlinArchiveTask
import org.jetbrains.kotlin.gradle.plugin.NATIVE_COMPILER_PLUGIN_CLASSPATH_CONFIGURATION_NAME
import org.jetbrains.kotlin.gradle.targets.android.internal.InternalKotlinTargetPreset
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.plugins.ide.idea.model.IdeaModel
import love.yinlin.adaptation.loadAdaptation
import love.yinlin.gradle.BuildDefaults
import love.yinlin.harmonybridge.configureHarmonyPlatformIde
import love.yinlin.harmonybridge.configureHarmonyIdeaSourceRoots
import love.yinlin.repository.Constants
import love.yinlin.repository.RepositorySettings
import love.yinlin.repository.loadApplicationSettings
import org.jetbrains.dokka.gradle.DokkaExtension
import org.jetbrains.dokka.gradle.engine.parameters.VisibilityModifier
import org.jetbrains.dokka.gradle.engine.plugins.DokkaHtmlPluginParameters
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.InternalKotlinGradlePluginApi
import java.net.URI
import javax.xml.parsers.DocumentBuilderFactory

buildscript {
    val kotlin = gradle.extensions.extraProperties.get("rachel.harmony.kotlin") as String
    val compose = gradle.extensions.extraProperties.get("rachel.harmony.cmp") as String
    val workspace = gradle.extensions.extraProperties.get("rachel.harmony.workspace") as File
    val mirror = gradle.extensions.extraProperties.get("rachel.harmony.mirror") as? String
    repositories {
        mirror?.let { maven("$it/central") }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:$kotlin") {
            exclude(group = "org.jetbrains.kotlin", module = "kotlin-native-utils")
        }
        classpath("org.jetbrains.kotlin:kotlin-serialization:$kotlin")
        classpath("org.jetbrains.kotlin:compose-compiler-gradle-plugin:$kotlin")
        classpath("org.jetbrains.compose:compose-gradle-plugin:$compose")
        classpath(files(workspace.resolve("kotlin-native-utils.jar")))
    }
    configurations.classpath { exclude(group = "org.jetbrains.kotlin", module = "kotlin-native-utils") }
}

plugins {
    idea
    alias(libs.plugins.dokka) apply false
    id("love.yinlin.adaptation") apply false
    id("love.yinlin.harmony-bridge") apply false
    id("love.yinlin.harmony-application") apply false
    id("love.yinlin.rachel") apply false
}

val workspace = gradle.extensions.extraProperties.get("rachel.harmony.workspace") as File
val repository = (gradle.extensions.extraProperties.get("rachel.harmony.directory") as File).parentFile!!
val konanData = gradle.extensions.extraProperties.get("rachel.harmony.konanData") as File
val mirror = gradle.extensions.extraProperties.get("rachel.harmony.mirror") as? String
val kotlinVersion = gradle.extensions.extraProperties.get("rachel.harmony.kotlin") as String
@Suppress("UNCHECKED_CAST")
val harmonyCompilerArgs = gradle.extensions.extraProperties.get("rachel.harmony.compilerArgs") as List<String>
@Suppress("UNCHECKED_CAST")
val ports = gradle.extensions.extraProperties.get("rachel.harmony.modules") as Map<String, String>
@Suppress("UNCHECKED_CAST")
val androidx = gradle.extensions.extraProperties.get("rachel.harmony.androidx") as Map<String, String>
val ktorVersion = gradle.extensions.extraProperties.get("rachel.harmony.ktor") as String
val ktorDependencies = mapOf(
    "ktor-io" to listOf("kotlinx-io-core"),
    "ktor-utils" to listOf("ktor-io", "kotlinx-serialization-core"),
    "ktor-http" to listOf("ktor-utils", "kotlinx-serialization-core"),
    "ktor-http-cio" to listOf("ktor-http", "ktor-io"),
    "ktor-network" to listOf("ktor-utils"),
    "ktor-network-tls" to listOf("ktor-http", "ktor-network", "ktor-utils"),
    "ktor-events" to listOf("ktor-utils"),
    "ktor-sse" to listOf("ktor-utils"),
    "ktor-websockets" to listOf("ktor-http", "ktor-utils"),
    "ktor-serialization" to listOf("ktor-websockets"),
    "ktor-websocket-serialization" to listOf("ktor-serialization"),
    "ktor-openapi-schema" to listOf("ktor-http", "ktor-io", "kotlinx-datetime", "kotlinx-serialization-core", "kotlinx-serialization-json"),
    "ktor-serialization-kotlinx" to listOf("ktor-openapi-schema", "ktor-serialization", "kotlinx-serialization-core"),
    "ktor-serialization-kotlinx-json" to listOf("ktor-serialization-kotlinx", "kotlinx-serialization-json", "kotlinx-serialization-json-io"),
    "ktor-client-core" to listOf("ktor-events", "ktor-http", "ktor-http-cio", "ktor-sse", "ktor-websocket-serialization"),
    "ktor-client-cio" to listOf("ktor-client-core", "ktor-http-cio", "ktor-network-tls", "ktor-websockets"),
    "ktor-client-content-negotiation" to listOf("ktor-client-core", "ktor-serialization"),
    "ktor-client-encoding" to listOf("ktor-client-core"),
    "ktor-client-websockets" to listOf("ktor-client-core")
)
val ktorInterops = mapOf(
    "ktor-io" to ("mutex" to "posix/interop/mutex.def"),
    "ktor-utils" to ("threadUtils" to "nix/interop/threadUtils.def"),
    "ktor-network" to ("network" to "nix/interop/network.def")
)
val androidxDependencies = mapOf(
    "collection" to listOf("annotation"),
    "graphics-shapes" to listOf("annotation", "collection"),
    "window-core" to listOf("annotation"),
    "lifecycle-common" to listOf("annotation", "atomicfu", "kotlinx-coroutines-core"),
    "lifecycle-runtime" to listOf("annotation", "collection", "lifecycle-common"),
    "lifecycle-viewmodel" to listOf("annotation", "collection", "atomicfu", "kotlinx-coroutines-core"),
    "savedstate" to listOf("annotation", "collection", "lifecycle-common", "atomicfu", "kotlinx-coroutines-core", "kotlinx-serialization-core"),
    "lifecycle-viewmodel-savedstate" to listOf("annotation", "collection", "lifecycle-common", "lifecycle-viewmodel", "savedstate", "kotlinx-coroutines-core", "kotlinx-serialization-core"),
    "navigationevent" to listOf("annotation", "collection", "runtime-annotation", "atomicfu", "kotlinx-coroutines-core"),
    "compose-runtime" to listOf("annotation", "collection", "runtime-annotation", "atomicfu", "kotlinx-coroutines-core"),
    "runtime-retain" to listOf("collection", "compose-runtime", "atomicfu", "kotlinx-coroutines-core"),
    "runtime-saveable" to listOf("collection", "compose-runtime", "lifecycle-runtime-compose", "savedstate-compose"),
    "lifecycle-runtime-compose" to listOf("annotation", "compose-runtime", "lifecycle-runtime", "kotlinx-coroutines-core"),
    "lifecycle-viewmodel-compose" to listOf("annotation", "compose-runtime", "runtime-saveable", "lifecycle-common", "lifecycle-runtime-compose",
        "lifecycle-viewmodel", "lifecycle-viewmodel-savedstate", "kotlinx-serialization-core"),
    "savedstate-compose" to listOf("compose-runtime", "savedstate"),
    "navigationevent-compose" to listOf("compose-runtime", "navigationevent"),
    "navigation3-runtime" to listOf("collection", "compose-runtime", "runtime-saveable", "lifecycle-runtime", "navigationevent", "savedstate", "savedstate-compose",
        "kotlinx-coroutines-core", "kotlinx-serialization-core"),
    "lifecycle-viewmodel-navigation3" to listOf("collection", "compose-runtime", "runtime-saveable", "lifecycle-viewmodel",
        "lifecycle-viewmodel-compose", "lifecycle-viewmodel-savedstate", "navigation3-runtime", "savedstate", "savedstate-compose")
)
val composeModules = setOf("compose-runtime", "runtime-saveable", "runtime-retain", "lifecycle-runtime-compose", "lifecycle-viewmodel-compose",
    "savedstate-compose", "navigationevent-compose", "navigation3-runtime", "lifecycle-viewmodel-navigation3", "application")
val composeRuntimeAliases = mapOf("runtime" to "compose-runtime", "runtime-saveable" to "runtime-saveable")
val cmpVersion = gradle.extensions.extraProperties.get("rachel.harmony.cmp") as String
val publishPorts = providers.gradleProperty("rachel.adaptation.publish").orNull == "true"
val buildDocs = providers.gradleProperty("rachel.dokka").orNull == "true"
val portVersion = gradle.extensions.extraProperties.get("rachel.adaptation.harmony.version") as String
val portRepository = repository.resolve("vendor/open-harmony/release/$portVersion/repository")
@Suppress("UNCHECKED_CAST")
val composeMavenModules = gradle.extensions.extraProperties.get("rachel.harmony.composeMavenModules") as Map<String, Pair<String, String>>
val sourceSetsByModule = mapOf(
    "ui-util" to listOf("nonJvmMain"),
    "ui-geometry" to emptyList(),
    "ui-unit" to listOf("nonAndroidMain", "nonJvmMain"),
    "ui-graphics" to listOf("nonAndroidMain", "skikoMain", "nonJvmMain"),
    "ui-text" to listOf("nonAndroidMain", "nonJvmMain", "nativeMain"),
    "ui-skiko" to listOf("nonAndroidMain", "nonAndroidExcludingWebMain", "nonJvmMain", "nativeMain"),
    "ui-backhandler" to listOf("jbMain"),
    "ui" to listOf("skikoMain", "nonJvmMain", "nativeMain"),
    "foundation-layout" to listOf("skikoMain", "nonJvmMain"),
    "animation-core" to listOf("nonJvmMain"),
    "animation" to listOf("nonAndroidMain", "nonJvmMain"),
    "animation-graphics" to emptyList(),
    "foundation" to listOf("skikoMain", "nonJvmMain", "nativeMain"),
    "material-ripple" to listOf("nonAndroidMain"),
    "material" to listOf("skikoMain", "nonJvmMain", "nativeMain"),
    "material3-ripple" to listOf("nonAndroidMain"),
    "material3" to listOf("skikoMain", "nonJvmMain", "nativeMain"),
    "material3-window-size-class" to listOf("skikoMain", "nonJvmMain"),
    "material3-adaptive-navigation-suite" to emptyList(),
    "adaptive" to listOf("nonAndroidMain"),
    "adaptive-layout" to listOf("skikoMain", "nativeMain"),
    "adaptive-navigation" to emptyList(),
    "adaptive-navigation3" to emptyList(),
    "navigation3-ui" to emptyList(),
    "components-resources" to listOf("skikoMain", "blockingMain", "nativeMain")
)
val apiDependencies = mapOf(
    "ui-unit" to listOf("ui-geometry"),
    "ui-graphics" to listOf("ui-unit", "skiko"),
    "ui-text" to listOf("ui-graphics", "ui-unit"),
    "ui-skiko" to listOf("ui-graphics", "ui-text", "skiko"),
    "ui" to listOf("ui-geometry", "ui-graphics", "ui-text", "ui-unit", "ui-util", "ui-skiko",
        "skiko", "runtime-retain", "runtime-saveable", "lifecycle-runtime-compose", "savedstate-compose"),
    "foundation-layout" to listOf("ui"),
    "animation-core" to listOf("kotlinx-coroutines-core"),
    "animation" to listOf("animation-core", "foundation-layout", "compose-runtime", "ui-geometry"),
    "animation-graphics" to listOf("animation", "foundation-layout", "compose-runtime", "ui", "ui-geometry"),
    "foundation" to listOf("collection", "animation", "compose-runtime", "ui", "ui-skiko"),
    "material-ripple" to listOf("foundation", "compose-runtime", "ui-util"),
    "material" to listOf("foundation", "foundation-layout", "material-ripple", "compose-runtime", "ui", "ui-text"),
    "material3-ripple" to listOf("foundation", "compose-runtime", "ui-util"),
    "material3" to listOf("foundation", "foundation-layout", "material-ripple", "compose-runtime", "ui", "ui-text", "graphics-shapes"),
    "material3-window-size-class" to listOf("compose-runtime", "ui", "ui-unit", "ui-util"),
    "material3-adaptive-navigation-suite" to listOf("material3", "adaptive", "window-core"),
    "adaptive" to listOf("foundation", "ui", "window-core"),
    "adaptive-layout" to listOf("adaptive", "animation", "animation-core", "foundation", "foundation-layout", "ui", "ui-geometry", "window-core"),
    "adaptive-navigation" to listOf("adaptive-layout", "foundation", "ui-util"),
    "adaptive-navigation3" to listOf("adaptive-navigation", "navigation3-ui", "navigationevent-compose"),
    "navigation3-ui" to listOf("navigation3-runtime", "animation", "ui", "navigationevent-compose", "lifecycle-runtime-compose", "savedstate-compose"),
    "components-resources" to listOf("compose-runtime", "foundation", "ui", "ui-text", "ui-graphics", "ui-unit")
)
val implementationDependencies = mapOf(
    "ui-geometry" to listOf("ui-util"),
    "ui-unit" to listOf("ui-util"),
    "ui-graphics" to listOf("ui-util"),
    "ui-text" to listOf("ui-util", "runtime-saveable", "skiko"),
    "ui-skiko" to listOf("ui-util"),
    "ui-backhandler" to listOf("ui-util", "navigationevent-compose"),
    "ui" to listOf("ui-backhandler", "lifecycle-viewmodel-compose", "lifecycle-viewmodel-savedstate", "navigationevent-compose"),
    "foundation-layout" to listOf("ui-util", "ui-unit"),
    "animation-core" to listOf("ui", "ui-unit", "ui-graphics", "ui-util"),
    "animation" to listOf("ui", "ui-util", "ui-graphics"),
    "animation-graphics" to listOf("ui-util"),
    "foundation" to listOf("foundation-layout", "ui-text", "ui-util", "graphics-shapes", "skiko"),
    "material-ripple" to listOf("animation"),
    "material" to listOf("animation", "animation-core", "ui-util"),
    "material3-ripple" to listOf("animation", "lifecycle-runtime"),
    "material3" to listOf("animation-core", "ui-util", "material3-ripple", "kotlinx-datetime", "skiko"),
    "material3-window-size-class" to listOf("lifecycle-runtime-compose"),
    "components-resources" to listOf("skiko")
)
val harmonyBuild = if (gradle.extensions.extraProperties.has("rachel.harmony.projects")) rootDir.resolve("build")
else repository.resolve("open-harmony/build/workspace")
val separateIdeaContentRoots = gradle.parent != null && providers.systemProperty("idea.sync.active").orNull == "true"
val ideaContentRoots = rootDir.resolve(".gradle/idea-content-roots")
val adaptationRoot = repository.resolve("ylcs-adaptation")
@Suppress("UNCHECKED_CAST")
val genericPorts = (gradle.extensions.extraProperties.get("rachel.harmony.genericMavenPorts") as Map<String, Pair<String, String>>)
    .map { (coordinate, route) ->
        val projectPath = gradle.extensions.extraProperties.get("rachel.adaptation.path.$coordinate") as String
        projectPath to (coordinate to route.first)
    }.toMap()
val allPorts = ports.mapKeys { ":${it.key}" } + genericPorts.mapValues { it.value.first }
val projectsByCoordinate = ports.entries.associate { (name, coordinate) -> coordinate to name } +
    composeRuntimeAliases.mapKeys { (artifact, _) -> "org.jetbrains.compose.runtime:$artifact" }
layout.buildDirectory.set(harmonyBuild)
idea.module {
    excludeDirs.addAll(files(".gradle", ".kotlin", "hap").files)
}

fun DokkaExtension.configureHarmonySiteHeader() {
    pluginsConfiguration.named("html", DokkaHtmlPluginParameters::class.java) {
        templatesDir.fileValue(repository.resolve("ylcs-module/dokka/templates"))
        homepageLink.set("../index.html")
    }
}

fun Project.configurePortPublication(coordinate: String, upstreamVersion: String? = null) {
    val docs = if (publishPorts || buildDocs) {
        apply(plugin = "org.jetbrains.dokka")
        val documentation = extensions.getByType<DokkaExtension>().apply {
            if (buildDocs) configureHarmonySiteHeader()
            dokkaPublications.named("html") {
                moduleName.set(coordinate)
                moduleVersion.set(portVersion)
                failOnWarning.set(false)
                val moduleDocumentation = adaptationRoot.resolve(coordinate.replace(':', '.')).resolve("MODULE.md")
                if (moduleDocumentation.isFile) includes.from(moduleDocumentation)
            }
            if (buildDocs) dokkaSourceSets.configureEach {
                if (name == "ohosArm64Main" || name == "harmonyMain") displayName.set("OpenHarmony")
            }
            val source = adaptationRoot.resolve(coordinate.replace(':', '.')).resolve("src")
            if (source.isDirectory) dokkaSourceSets.configureEach {
                sourceLink {
                    localDirectory.fileValue(source)
                    remoteUrl.set(providers.environmentVariable("GITHUB_SHA").orElse("main").map { revision ->
                        URI("https://github.com/rachel-ylcs/ylcs-kmp/tree/$revision/ylcs-adaptation/${coordinate.replace(':', '.')}/src")
                    })
                    remoteLineSuffix.set("#L")
                }
            }
            if (coordinate == "io.ktor:ktor-client-websockets") {
                // Ktor ships this artifact as a dependency facade with one internal declaration.
                dokkaSourceSets.configureEach {
                    perPackageOption {
                        matchingRegex.set("""io\.ktor\.client\.plugins\.websocket\.empty""")
                        documentedVisibilities.set(setOf(VisibilityModifier.Internal))
                    }
                }
            }
        }.dokkaPublications.named("html")
        tasks.register<Jar>("harmonyJavadocJar") {
            archiveClassifier.set("javadoc")
            dependsOn("dokkaGeneratePublicationHtml")
            from(documentation.flatMap { it.outputDirectory })
            doLast {
                check(documentation.get().outputDirectory.get().asFile.resolve("index.html").isFile) { "Missing Dokka entry page for $coordinate" }
            }
        }
    } else null

    if (!publishPorts) return
    val upstreamPom = upstreamVersion?.let { version ->
        configurations.detachedConfiguration(dependencies.create("$coordinate:$version@pom")).apply {
            isTransitive = false
            resolutionStrategy.useGlobalDependencySubstitutionRules.set(false)
        }
    }
    pluginManager.withPlugin("maven-publish") {
        extensions.configure<PublishingExtension> {
            publications.withType<MavenPublication>().matching { it.name == "kotlinMultiplatform" }.configureEach {
                groupId = "love.yinlin.adaptation.harmony.${coordinate.substringBefore(':')}"
                artifactId = coordinate.substringAfter(':')
                version = portVersion
                artifact(docs!!)
                pom {
                    name.set("Rachel OpenHarmony ${coordinate.substringAfter(':')}")
                    description.set("OpenHarmony ARM64 adaptation of $coordinate")
                    url.set("https://github.com/rachel-ylcs/ylcs-kmp")
                    if (upstreamPom == null) {
                        licenses {
                            license {
                                name.set("The Apache Software License, Version 2.0")
                                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                            }
                        }
                    }
                    else withXml {
                        val parser = DocumentBuilderFactory.newInstance().apply {
                            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                            isXIncludeAware = false
                        }
                        val original = parser.newDocumentBuilder().parse(upstreamPom.singleFile)
                        original.getElementsByTagName("licenses").item(0)?.let { licenses ->
                            val destination = asElement()
                            destination.appendChild(destination.ownerDocument.importNode(licenses, true))
                        }
                    }
                }
            }
            repositories.maven {
                name = "AdaptationRelease"
                url = uri(portRepository)
            }
        }
    }
}

subprojects {
    layout.buildDirectory.set(harmonyBuild.resolve(path.removePrefix(":").replace(':', '/')))
    extra["kotlin.native.home"] = workspace.resolve("dist").absolutePath
    if (separateIdeaContentRoots && projectDir.toPath().startsWith(repository.toPath()) &&
        (path.startsWith(":ylcs-module:") || path.startsWith(":ylcs-app:")) && buildFile.isFile) {
        val moduleRoot = ideaContentRoots.resolve(path.removePrefix(":").replace(':', '/')).apply { mkdirs() }
        pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") { configureHarmonyIdeaSourceRoots(moduleRoot) }
        pluginManager.withPlugin("idea") {
            extensions.configure<IdeaModel> {
                // IDEA imports Kotlin source-set roots separately. Move only the Gradle module's umbrella root.
                module.contentRoot = moduleRoot
                module.excludeDirs = module.excludeDirs.filterTo(linkedSetOf()) { it.toPath().startsWith(moduleRoot.toPath()) }
            }
        }
    }
    pluginManager.withPlugin("love.yinlin.rachel") {
        val defaults = extensions.getByType<BuildDefaults>().apply {
            namespace = "love.yinlin"
            stripFirstPathSegment = true
            publishing.version = libs.versions.rachel.get()
            languageFeatures = harmonyCompilerArgs
        }
        if (path.startsWith(":ylcs-app:")) {
            val configuration = RepositorySettings().apply {
                loadApplicationSettings(repository.resolve("gradle/application.properties"))
            }
            extensions.add("repositoryConfiguration", Constants(project, objects.directoryProperty().fileValue(repository).get(), configuration, defaults))
        }
    }
    genericPorts[path]?.let { (coordinate, version) -> configurePortPublication(coordinate, version) }
    if (path in allPorts) {
        pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
            extensions.configure<KotlinMultiplatformExtension> {
                // The Harmony platform core and its consumers must agree on experimental language features.
                compilerOptions.freeCompilerArgs.addAll(harmonyCompilerArgs)
                sourceSets.matching { it.name == "harmonyMain" }.configureEach {
                    dependencies { implementation(project(":ylcs-module:platform:native:harmony:core")) }
                }
            }
        }
    }
    if (parent != rootProject || name !in ports) return@subprojects
    extra["kotlin.mpp.applyDefaultHierarchyTemplate"] = "false"
    apply(plugin = "org.jetbrains.kotlin.multiplatform")
    configureHarmonyPlatformIde(workspace)
    if (name in composeModules || name in sourceSetsByModule) apply(plugin = "org.jetbrains.kotlin.plugin.compose")
    val coordinate = ports[name]
    if (coordinate != null) {
        configurePortPublication(coordinate)
        if (publishPorts) apply(plugin = "maven-publish")
    }
    val adaptation = coordinate?.let { adaptationRoot.resolve(it.replace(':', '.')) }
    if (coordinate != null && adaptation?.resolve("build.gradle.kts")?.isFile == true) {
        loadAdaptation(adaptation, coordinate, "harmony")
    }
    val androidxVersion = coordinate?.let(androidx::get)
    val ktor = coordinate?.startsWith("io.ktor:") == true
    if (ktor) {
        version = ktorVersion
        apply(plugin = "org.jetbrains.kotlin.plugin.serialization")
    }
    if (androidxVersion != null) {
        version = androidxVersion
        if (name in setOf("savedstate", "lifecycle-viewmodel-savedstate", "navigation3-runtime")) apply(plugin = "org.jetbrains.kotlin.plugin.serialization")
        if (name == "lifecycle-common") {
            dependencies.add(NATIVE_COMPILER_PLUGIN_CLASSPATH_CONFIGURATION_NAME,
                "org.jetbrains.kotlin:kotlin-atomicfu-compiler-plugin-embeddable:$kotlinVersion")
        }
    }
    repositories {
        mirror?.let { maven("$it/central") }
        mavenCentral()
    }

    configurations.configureEach {
        if (name.startsWith("dokka", ignoreCase = true)) return@configureEach
        val consumerAttributes = attributes
        resolutionStrategy.dependencySubstitution {
            all {
                val module = requested as? ModuleComponentSelector ?: return@all
                val coordinate = "${module.group}:${module.module}"
                if (coordinate == "org.jetbrains:annotations") {
                    val platform = consumerAttributes.getAttribute(KotlinPlatformType.attribute)
                    if (platform != KotlinPlatformType.native && platform != KotlinPlatformType.common) return@all
                }
                val local = projectsByCoordinate[coordinate] ?: return@all
                useTarget(project(":$local"))
            }
        }
    }

    @OptIn(ExperimentalKotlinGradlePluginApi::class, InternalKotlinGradlePluginApi::class)
    extensions.configure<KotlinMultiplatformExtension> {
        if (coordinate != null && publishPorts) publishing.publicationFormat.set(KotlinPublicationFormat.KOTLIN_ARCHIVE)
        // The patched Native utilities add the real OHOS preset to this isolated KGP.
        @Suppress("UNCHECKED_CAST")
        val preset = presetFunctions.presets.getByName("ohosArm64") as InternalKotlinTargetPreset<KotlinNativeTarget>
        val target = presetFunctions.configureOrCreate("ohosArm64", preset, project)
        target.compilations.configureEach {
            cinterops.configureEach { extraOpts("-Xkonan-data-dir", konanData.invariantSeparatorsPath) }
        }
        val harmonyMain = sourceSets.create("harmonyMain") {
            dependsOn(sourceSets.getByName("commonMain"))
            if (coordinate?.startsWith("org.jetbrains.kotlinx:") == true) {
                adaptation?.let { kotlin.srcDir(it.resolve("src/harmonyMain/kotlin")) }
            }
        }
        if (ktor) {
            compilerOptions {
                optIn.addAll("kotlinx.cinterop.ExperimentalForeignApi", "kotlin.experimental.ExperimentalNativeApi")
            }
            val commonMain = sourceSets.getByName("commonMain") {
                kotlin.srcDir(file("common/src"))
                dependencies {
                    api(project(":kotlinx-coroutines-core"))
                    implementation(project(":atomicfu"))
                    ktorDependencies.getValue(project.name).forEach { api(project(":$it")) }
                }
            }
            var parent = commonMain
            for (sourceSet in listOf("nonJvm", "jvmAndPosix", "posix", "nix", "nonDarwinPosix", "linux")) {
                val source = file("$sourceSet/src")
                if (source.isDirectory) {
                    parent = sourceSets.create("${sourceSet}Main") {
                        dependsOn(parent)
                        kotlin.srcDir(source)
                    }
                }
            }
            harmonyMain.dependsOn(parent)
            adaptation?.let { harmonyMain.kotlin.srcDir(it.resolve("src/harmonyMain/kotlin")) }
            ktorInterops[name]?.let { (interop, definition) ->
                target.compilations.getByName("main").cinterops.create(interop) {
                    definitionFile.set(file(definition))
                }
            }
        }
        if (androidxVersion != null) {
            compilerOptions {
                optIn.add("kotlin.contracts.ExperimentalContracts")
                if (name == "collection") optIn.add("kotlinx.cinterop.ExperimentalForeignApi")
                if (name == "lifecycle-runtime") optIn.add("kotlin.experimental.ExperimentalNativeApi")
            }
            val commonMain = sourceSets.getByName("commonMain") {
                kotlin.srcDir(file("commonMain"))
                dependencies {
                    androidxDependencies[project.name].orEmpty().forEach { api(project(":$it")) }
                }
            }
            var parent = commonMain
            for (sourceSet in listOf("nonJvmMain", "nonAndroidMain", "nativeMain", "unixMain")) {
                // Collection's two platform lock implementations are replaced together on OHOS.
                if (project.name == "collection" && sourceSet == "unixMain") continue
                val source = file(sourceSet)
                if (source.isDirectory) {
                    parent = sourceSets.create(sourceSet) {
                        dependsOn(parent)
                        kotlin.srcDir(source)
                        if (project.name == "lifecycle-runtime" && sourceSet == "nativeMain") {
                            kotlin.exclude("androidx/lifecycle/LifecycleRegistry.native.kt", "androidx/lifecycle/MainDispatcherChecker.native.kt")
                        }
                    }
                }
            }
            harmonyMain.dependsOn(parent)
            adaptation?.let { harmonyMain.kotlin.srcDir(it.resolve("src/harmonyMain/kotlin")) }
        }
        if (name in sourceSetsByModule) {
            val module = project.name
            version = composeMavenModules[module]?.second ?: cmpVersion
            compilerOptions {
                optIn.addAll("androidx.compose.ui.ExperimentalComposeUiApi", "androidx.compose.ui.InternalComposeUiApi",
                    "kotlin.contracts.ExperimentalContracts")
                if (module in setOf("ui", "ui-graphics", "ui-text", "ui-skiko")) optIn.add("androidx.compose.ui.graphics.ExperimentalGraphicsApi")
                if (module in setOf("ui", "ui-text", "ui-skiko")) optIn.add("androidx.compose.ui.text.ExperimentalTextApi")
                if (module == "ui") optIn.add("androidx.compose.ui.platform.ExperimentalComposeUiHostApi")
                if (module == "ui-skiko") optIn.addAll("kotlinx.cinterop.ExperimentalForeignApi", "kotlin.experimental.ExperimentalNativeApi")
                if (module == "foundation") optIn.addAll("androidx.compose.foundation.ExperimentalFoundationApi", "androidx.compose.ui.text.InternalTextApi", "kotlin.experimental.ExperimentalNativeApi")
                if (module in setOf("material3", "material3-adaptive-navigation-suite")) optIn.addAll("androidx.compose.material3.ExperimentalMaterial3Api",
                    "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi", "androidx.compose.foundation.ExperimentalFoundationApi",
                    "androidx.compose.animation.ExperimentalAnimationApi", "kotlin.time.ExperimentalTime")
                if (module in setOf("adaptive-layout", "adaptive-navigation", "adaptive-navigation3", "material3-adaptive-navigation-suite")) {
                    optIn.add("androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi")
                }
                if (module == "components-resources") {
                    optIn.addAll("org.jetbrains.compose.resources.InternalResourceApi", "org.jetbrains.compose.resources.ExperimentalResourceApi",
                        "kotlinx.cinterop.ExperimentalForeignApi")
                }
            }
            var upstream = sourceSets.getByName("commonMain") {
                if (module == "animation-graphics") {
                    kotlin.srcDir(adaptationRoot.resolve("org.jetbrains.compose.animation.animation-graphics/src/adaptationMain/kotlin"))
                }
                dependencies {
                    val apiProjects = apiDependencies[module].orEmpty()
                    for (name in apiProjects) api(project(":$name"))
                    val implementationProjects = listOf("compose-runtime", "annotation", "collection", "atomicfu", "kotlinx-coroutines-core") +
                        implementationDependencies[module].orEmpty()
                    for (name in implementationProjects - apiProjects.toSet()) implementation(project(":$name"))
                }
            }
            for (name in sourceSetsByModule.getValue(module)) {
                val source = file("src/$name/kotlin")
                check(source.isDirectory) { "Missing Compose source set for $module at $source" }
                upstream = sourceSets.create(name) {
                    dependsOn(upstream)
                    kotlin.srcDir(source)
                    if (module == "foundation" && name == "nativeMain") {
                        kotlin.exclude("androidx/compose/foundation/text/KeyEventHelpers.native.kt",
                            "androidx/compose/foundation/text/contextmenu/internal/ProvideDefaultPlatformTextContextMenuProviders.native.kt")
                    }
                    if (module == "foundation" && name == "skikoMain") {
                        kotlin.exclude("androidx/compose/foundation/content/MediaType.skiko.kt",
                            "androidx/compose/foundation/content/TransferableContent.skiko.kt",
                            "androidx/compose/foundation/content/internal/ReceiveContentDragAndDropNode.skiko.kt")
                    }
                    if (module == "material3" && name == "nonJvmMain") {
                        kotlin.exclude("androidx/compose/material3/CalendarLocale.nonJvm.kt")
                    }
                    if (module == "components-resources" && name == "nativeMain") {
                        adaptation?.let { kotlin.srcDir(it.resolve("src/adaptationMain/kotlin")) }
                    }
                }
            }
            val shared = adaptation?.resolve("src/adaptationMain/kotlin")
            if (module !in setOf("animation-graphics", "components-resources") && shared?.isDirectory == true) {
                val parent = upstream
                upstream = sourceSets.create("adaptationMain") {
                    dependsOn(parent)
                    kotlin.srcDir(shared)
                }
            }
            sourceSets.getByName("harmonyMain") {
                dependsOn(upstream)
                adaptation?.let { kotlin.srcDir(it.resolve("src/harmonyMain/kotlin")) }
            }
        }
        target.compilations.getByName("main").defaultSourceSet.dependsOn(harmonyMain)
    }

    tasks.withType<KotlinNativeCompile>().configureEach {
        compilerOptions.freeCompilerArgs.add("-Xkonan-data-dir=${konanData.invariantSeparatorsPath}")
    }
    tasks.withType<KotlinNativeLink>().configureEach {
        toolOptions.freeCompilerArgs.add("-Xkonan-data-dir=${konanData.invariantSeparatorsPath}")
    }

    if (coordinate != null) {
        // Only the isolated verification build substitutes the public Maven coordinates.
        group = "love.yinlin.harmony.port"
        tasks.named<KotlinNativeCompile>("compileKotlinOhosArm64") {
            compilerOptions.moduleName.set(coordinate)
        }
    }
}

if (publishPorts) {
    tasks.register<WriteProperties>("publishPortsToReleaseRepository") {
        group = "publishing"
        description = "Stage all OpenHarmony port KARs and their version identity"
        @Suppress("UNCHECKED_CAST")
        val ktorModules = gradle.extensions.extraProperties.get("rachel.harmony.ktorModules") as List<String>
        check(ports.keys.containsAll(ktorModules.map { it.substringAfterLast('/') })) { "Prepare the full OpenHarmony source set before staging a release" }
        @Suppress("UNCHECKED_CAST")
        val mavenPorts = gradle.extensions.extraProperties.get("rachel.harmony.mavenPorts") as Map<String, Pair<String, String>>
        check(mavenPorts.values.map { it.second }.toSet() == allPorts.values.toSet()) { "Published OpenHarmony coordinates do not match the generated bridge Maven catalog" }
        dependsOn(allPorts.keys.map { "$it:publishKotlinMultiplatformPublicationToAdaptationReleaseRepository" })
        destinationFile.fileValue(portRepository.resolve("adaptation-release.properties"))
        property("platform", "harmony")
        property("version", portVersion)
        property("sha256", gradle.extensions.extraProperties.get("rachel.adaptation.harmony.sha256") as String)
        property("modules", allPorts.values.map { "love.yinlin.adaptation.harmony.$it" }.sorted().joinToString(","))
    }
}

if (buildDocs) {
    apply(plugin = "org.jetbrains.dokka")
    for (path in allPorts.keys) dependencies.add("dokka", dependencies.project(mapOf("path" to path)))
    @Suppress("UNCHECKED_CAST")
    val libraries = (gradle.extensions.extraProperties.properties["rachel.harmony.projects"] as? List<String>).orEmpty()
    for (path in libraries.filter { it.startsWith(":ylcs-module:") }) {
        val library = project(path)
        library.pluginManager.withPlugin("org.jetbrains.dokka") {
            library.extensions.getByType<DokkaExtension>().configureHarmonySiteHeader()
            library.afterEvaluate {
                val kotlin = extensions.getByType<KotlinMultiplatformExtension>()
                val harmonyMain = kotlin.targets.getByName("ohosArm64").compilations.getByName("main")
                val documented = harmonyMain.allKotlinSourceSets.map { it.name }.toSet()
                extensions.getByType<DokkaExtension>().dokkaSourceSets.configureEach {
                    if (name in documented) {
                        // Use the same dependency variants as the OHOS compiler for shared source sets.
                        classpath.setFrom(harmonyMain.compileDependencyFiles)
                        if (name == harmonyMain.defaultSourceSet.name || name == "harmonyMain") displayName.set("OpenHarmony")
                    }
                    else suppress.set(true)
                }
            }
            dependencies.add("dokka", dependencies.project(mapOf("path" to path)))
        }
    }
    extensions.configure<DokkaExtension> {
        configureHarmonySiteHeader()
        dokkaPublications.named("html") {
            moduleName.set("Rachel OpenHarmony")
            failOnWarning.set(false)
            outputDirectory.set(repository.resolve("ylcs-docs/docs/overrides/dokka/harmony"))
        }
    }
}

if (providers.gradleProperty("rachel.adaptation.framework.fragment").orNull == "true") {
    val fragmentRepository = repository.resolve("vendor/release/framework-harmony")
    @Suppress("UNCHECKED_CAST")
    val paths = gradle.extensions.extraProperties.properties["rachel.harmony.projects"] as? List<String> ?: emptyList()
    val stage = tasks.register("publishHarmonyFrameworkFragments")
    for (path in paths.filter { it.startsWith(":ylcs-module:") }) {
        val library = project(path)
        library.pluginManager.withPlugin("maven-publish") {
            stage.configure { dependsOn("$path:publishKotlinMultiplatformPublicationToHarmonyFrameworkFragmentRepository") }
            gradle.projectsEvaluated {
                library.tasks.named<AssembleKotlinArchiveTask>("assembleKotlinArchive") {
                    val owned = archiveContents.get().filter { entry ->
                        val prefix = entry.pathPrefix.get()
                        prefix == "platform/ohosArm64" || prefix.startsWith("cinterop/ohosArm64/") || prefix.startsWith("resources/ohosArm64")
                    }
                    check(owned.any { it.pathPrefix.get() == "platform/ohosArm64" }) { "Missing the OpenHarmony compiler output for $path" }
                    archiveContents.set(owned)
                    targetsCrossCompilationChecks.set(emptyList())
                    targetsNotPublishableOnCurrentHost.set(emptySet())
                }
            }
            library.extensions.configure<PublishingExtension> {
                repositories.maven {
                    name = "HarmonyFrameworkFragment"
                    url = uri(fragmentRepository)
                }
            }
        }
    }
}
