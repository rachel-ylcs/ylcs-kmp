package love.yinlin.nativebridge

import love.yinlin.adaptation.localAdaptation
import love.yinlin.nativebinary.NativeReleaseSymbols
import love.yinlin.nativeide.configureNativeForwardDeclarationsIde
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.artifacts.component.ComponentSelector
import org.gradle.api.attributes.Attribute
import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.invocation.Gradle
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.bundling.Zip
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet
import org.jetbrains.kotlin.gradle.plugin.mpp.Executable
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinSharedNativeCompilation
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType
import org.jetbrains.kotlin.konan.target.HostManager
import java.util.Properties
import java.io.File

class NativeBridgePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val bridge = project.extensions.create("nativeBridge", NativeBridgeExtension::class.java)
        val application = project.extensions.create("nativeApplication", NativeApplicationExtension::class.java)
        application.baseName.convention(project.name)
        val extras = project.gradle.extensions.extraProperties
        val nativeCompose = !extras.has("rachel.native.compose") || extras.get("rachel.native.compose") == true
        if (!nativeCompose) {
            bridge.localSdlSource.disallowChanges()
            return
        }
        if (extras.has("love.yinlin.nativeCompose.generation")) {
            val generation = extras.get("love.yinlin.nativeCompose.generation") as File
            bridge.localSdlSource.fileValue(generation.resolve("sdl/source"))
        }
        bridge.localSdlSource.disallowChanges()
        val compatibility = Properties().apply {
            checkNotNull(NativeBridgePlugin::class.java.classLoader.getResourceAsStream("rachel-native-bridge.properties")).use { load(it) }
        }
        val compilerArgs = compatibility.getProperty("native.compiler.args").split(',')
        bridge.redirect("skiko-core") {
            upstream.set("org.jetbrains.skiko:skiko")
            upstreamVersion.set(selectedVersion(project, "skiko-core", compatibility.getProperty("skiko.upstream.version")))
            targets.set(setOf("mingw_x64", "linux_x64", "macos_arm64"))
            module.set(compatibility.getProperty("skiko.port.module"))
        }
        bridge.redirect("skiko-skottie") {
            upstream.set("org.jetbrains.skiko:skiko-skottie")
            upstreamVersion.set(selectedVersion(project, "skiko-skottie", compatibility.getProperty("skiko.upstream.version")))
            targets.set(setOf("mingw_x64", "linux_x64", "macos_arm64"))
            module.set(compatibility.getProperty("skiko.skottie.module"))
        }
        for (artifact in compatibility.getProperty("compose.ui.modules").split(',')) {
            val ruleName = "compose-$artifact"
            bridge.redirect(ruleName) {
                upstream.set(compatibility.getProperty("compose.$artifact.upstream", "org.jetbrains.compose.ui:$artifact"))
                upstreamVersion.set(selectedVersion(project, ruleName, compatibility.getProperty("compose.$artifact.upstream.version", compatibility.getProperty("compose.upstream.version"))))
                targets.set(compatibility.getProperty("compose.$artifact.targets").split(',').toSet())
                metadataTargets.set(compatibility.getProperty("compose.$artifact.metadata.targets").split(',').toSet())
                module.set(compatibility.getProperty("compose.$artifact.module"))
            }
        }
        for (key in compatibility.stringPropertyNames().filter { it.startsWith("generic.") && ':' in it }.sorted()) {
            val coordinate = key.removePrefix("generic.")
            val [version, targets] = compatibility.getProperty(key).split(',').let { it.first() to it.drop(1).toSet() }
            bridge.redirect("generic-$coordinate") {
                upstream.set(coordinate)
                upstreamVersion.set(version)
                this.targets.set(targets)
                module.set("love.yinlin.adaptation.native.$coordinate:${compatibility.getProperty("generic.port.version")}")
            }
        }
        project.pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
            project.configureNativeForwardDeclarationsIde()
            val kotlin = project.extensions.getByType(KotlinMultiplatformExtension::class.java)
            kotlin.targets.withType(KotlinNativeTarget::class.java).configureEach {
                if (konanTarget.name in NativeRuntimeAttributes.artifactSuffixes) {
                    // Port KLIBs record their pre-release features. Kotlin checks them when loading the library.
                    compilations.configureEach {
                        compileTaskProvider.configure { compilerOptions.freeCompilerArgs.addAll(compilerArgs) }
                    }
                }
                if (konanTarget.name == "mingw_x64" && System.getProperty("os.name").startsWith("Windows")) {
                    binaries.withType(Executable::class.java).configureEach {
                        val binary = this
                        binary.linkTaskProvider.configure {
                            inputs.property("nativeWindowsManifest", NativeWindowsResources.applicationManifest)
                            doLast("ensureNativeWindowsManifest") { NativeWindowsResources.ensureManifest(binary.outputFile) }
                        }
                    }
                }
                NativeReleaseSymbols.configure(project, this)
            }
            configureReport(project, kotlin, bridge)
            NativePortDependencyAudit.configure(project, kotlin, bridge) { sourceProperty(project, "source", it) as? ComponentSelector }
            configureRedirects(project, kotlin, bridge)
            project.afterEvaluate {
                bridge.redirects.forEach(NativeDependencyRule::validate)
                val ownedRules = compatibility.getProperty("compose.ui.modules").split(',').map { "compose-$it" } + listOf("skiko-core", "skiko-skottie")
                for (name in ownedRules) {
                    val rule = bridge.redirects.getByName(name)
                    require("macos_arm64" in rule.targets.get() && "macos_arm64" in rule.metadataTargets.get()) { "$name: macOS is an owned Native target; official artifact fallback is disabled" }
                    if (rule.module.isPresent) require(rule.module.get().substringBefore(':') != rule.upstream.get().substringBefore(':')) { "$name: an owned port cannot redirect back to the official Maven group" }
                }
                NativeMetadataAliases.configure(project, kotlin, bridge)
                NativeSourceMetadata.configure(project, kotlin, bridge) { sourceProperty(project, "source", it) is ComponentSelector }
                if (project.plugins.hasPlugin("org.jetbrains.compose")) ComposeResourceGeneration.configure(project, kotlin, bridge)
                if (bridge.skikoTestRuntimeEnabled.get()) SkikoTestRuntime.configure(project, bridge)
                if (application.enabled.get()) {
                    SkikoApplicationDependencies.configure(project, application, bridge)
                    configureApplication(project, kotlin, application)
                }
                ComposeApplicationResources.configure(project, kotlin, application.enabled.get())
            }
        }
    }

    private fun configureReport(project: Project, kotlin: KotlinMultiplatformExtension, bridge: NativeBridgeExtension) {
        project.tasks.register("nativeBridgeReport") {
            group = "help"
            description = "Show configured Native redirects, local adaptation scripts and resolution configurations"
            doLast {
                val nativeTargets = kotlin.targets.withType(KotlinNativeTarget::class.java)
                project.logger.lifecycle("Native Bridge configured redirects for ${project.path} (no dependency resolution)")
                for (rule in bridge.redirects.filter { it.metadataTargets.get() != it.targets.get() }) {
                    project.logger.lifecycle("Shared metadata ${rule.name}: ${rule.metadataTargets.get().joinToString()}; concrete redirects: ${rule.targets.get().joinToString()}")
                }
                if (nativeTargets.isEmpty()) project.logger.lifecycle("No Native targets; no Native redirects apply.")
                for (target in nativeTargets) {
                    val configuration = target.compilations.getByName("main").compileDependencyConfigurationName
                    project.logger.lifecycle("Target ${target.name} (${target.konanTarget.name}); configuration=$configuration")
                    for (rule in bridge.redirects.filter { target.konanTarget.name in it.targets.get() }) {
                        val source = sourceProperty(project, "sourceInfo", rule.name) as? Map<*, *>
                        val replacement = when {
                            source != null -> "included build ${source["build"]}, project ${source["project"]}"
                            rule.projectPath.isPresent -> "project ${rule.projectPath.get()}"
                            else -> "Maven ${rule.module.get()}"
                        }
                        project.logger.lifecycle("  ${rule.name}: ${rule.upstream.get()}:${rule.upstreamVersion.get()} -> $replacement")
                        val adaptation = source?.get("adaptation") as? String
                        if (!adaptation.isNullOrBlank()) project.logger.lifecycle("    adaptation: $adaptation")
                    }
                    val insight = if (project.path == ":") ":dependencyInsight" else "${project.path}:dependencyInsight"
                    project.logger.lifecycle("  Actual graph: $insight --configuration $configuration --dependency <group:artifact>")
                }
            }
        }
    }

    private fun configureRedirects(project: Project, kotlin: KotlinMultiplatformExtension, bridge: NativeBridgeExtension) {
        val targetAttribute = Attribute.of("org.jetbrains.kotlin.native.target", String::class.java)
        val metadataTargets = mutableMapOf<String, Set<String>>()
        val metadataSourceSets = mutableMapOf<String, KotlinSourceSet>()
        kotlin.sourceSets.configureEach {
            // IDE metadata resolution has a separate configuration from Native compilation.
            metadataSourceSets["${name}ResolvableDependenciesMetadata"] = this
        }
        kotlin.targets.configureEach {
            compilations.configureEach {
                val compilation = this
                if (compilation is KotlinSharedNativeCompilation) {
                    metadataTargets[compilation.compileDependencyConfigurationName] = compilation.konanTargets.map { it.name }.toSet()
                }
            }
        }
        project.configurations.configureEach {
            val configuration = this
            resolutionStrategy.dependencySubstitution {
                val substitutions = this
                substitutions.all {
                    val dependency = this
                    val requested = dependency.requested as? ModuleComponentSelector ?: return@all
                    val target = configuration.attributes.getAttribute(targetAttribute)
                    val platform = configuration.attributes.getAttribute(KotlinPlatformType.attribute)
                    val participants = when {
                        target != null -> setOf(target)
                        metadataTargets[configuration.name] != null -> metadataTargets.getValue(configuration.name)
                        metadataSourceSets[configuration.name] != null -> {
                            val source = metadataSourceSets.getValue(configuration.name)
                            kotlin.targets.filter { it.platformType != KotlinPlatformType.common && it.compilations.any { compilation -> source in compilation.allKotlinSourceSets } }
                                .map { (it as? KotlinNativeTarget)?.konanTarget?.name ?: it.platformType.name }.toSet()
                        }
                        platform == KotlinPlatformType.common -> kotlin.targets.filter { it.platformType != KotlinPlatformType.common }
                            .map { (it as? KotlinNativeTarget)?.konanTarget?.name ?: it.platformType.name }.toSet()
                        else -> emptySet()
                    }
                    val coordinate = "${requested.group}:${requested.module}"
                    val local = if (participants.all { it in NativeRuntimeAttributes.artifactSuffixes }) project.gradle.localAdaptation(coordinate, participants) else null
                    if (local != null) {
                        NativeVersionSelection.validate(requested, local.version, coordinate)
                        dependency.useTarget(local.selector(substitutions::project), "Local Native adaptation of $coordinate")
                        return@all
                    }
                    val portRules = bridge.redirects.filter { it.matchesPort(requested.group, requested.module) }
                    if (portRules.isNotEmpty()) {
                        require(portRules.size == 1) { "Ambiguous Native ports for ${requested.displayName}" }
                        val rule = portRules.single()
                        NativeVersionSelection.validate(requested, rule.module.get().substringAfterLast(':'), "${rule.name} / published Native port")
                        return@all
                    }
                    val rules = bridge.redirects.filter { rule ->
                        rule.matchesUpstream(requested.group, requested.module, target) &&
                            if (target != null) target in rule.targets.get()
                            else participants.isNotEmpty() && rule.metadataTargets.get().containsAll(participants)
                    }
                    if (rules.isEmpty()) return@all
                    require(rules.size == 1) { "Ambiguous Native redirects for ${requested.displayName} in ${configuration.name}" }
                    val rule = rules.single()
                    rule.validate()
                    // Published Native dependencies use the Rachel-upstream composite version.
                    // Mixed JVM/Native metadata aliases retain it while restoring upstream module names.
                    val constraint = requested.versionConstraint
                    val requestedVersion = constraint.strictVersion.ifEmpty { constraint.requiredVersion.ifEmpty { constraint.preferredVersion } }
                    val portVersion = rule.module.orNull?.substringAfterLast(':')
                    val selectedVersion = if (requestedVersion == portVersion) portVersion else rule.upstreamVersion.get()
                    NativeVersionSelection.validate(requested, selectedVersion, rule.name)
                    val sourceSelector = sourceProperty(project, "source", rule.name) as? ComponentSelector
                    val maintainer = project.gradle.extensions.extraProperties.let {
                        it.has("love.yinlin.nativeCompose.maintainer") && it.get("love.yinlin.nativeCompose.maintainer") == true
                    }
                    check(!maintainer || sourceSelector != null || rule.projectPath.isPresent) {
                        "Native Compose maintainer mode requires a local project for ${rule.name}; Maven fallback is disabled. Register its source project in adaptations."
                    }
                    val replacement = sourceSelector ?: if (rule.projectPath.isPresent) substitutions.project(rule.projectPath.get())
                    else substitutions.module(rule.module.get())
                    dependency.useTarget(replacement, "Rachel Native port: ${rule.name}, target=${target ?: "common"}")
                }
            }
        }
    }

    private fun sourceProperty(project: Project, property: String, rule: String): Any? {
        val key = "love.yinlin.nativeBridge.$property.$rule"
        var build: Gradle? = project.gradle
        // Gradle flattens duplicate included builds and may register their selectors in the parent only.
        while (build != null) {
            val extras = build.extensions.extraProperties
            if (extras.has(key)) return extras.get(key)
            build = build.parent
        }
        return null
    }

    private fun selectedVersion(project: Project, rule: String, fallback: String): String {
        val properties = project.gradle.extensions.extraProperties
        val key = "love.yinlin.nativeBridge.version.$rule"
        return if (properties.has("love.yinlin.nativeCompose.maintainer") && properties.get("love.yinlin.nativeCompose.maintainer") == true && properties.has(key)) properties.get(key) as String
        else fallback
    }

    private fun configureApplication(project: Project, kotlin: KotlinMultiplatformExtension, application: NativeApplicationExtension) {
        kotlin.targets.withType(KotlinNativeTarget::class.java).configureEach {
            val target = this
            if (target.konanTarget.name !in setOf("mingw_x64", "linux_x64", "macos_arm64")) return@configureEach
            if (target.binaries.withType(Executable::class.java).isEmpty()) {
                target.binaries.executable {
                    entryPoint = application.entryPoint.get()
                    baseName = application.baseName.get()
                }
            }
            val runtime = application.runtimes.maybeCreate(target.konanTarget.name)
            val renamedArtifacts = runtime.artifacts.get().map { [coordinate, filename] ->
                require(filename.isNotBlank() && filename !in setOf(".", "..") && filename.none { it in "/\\:" }) {
                    "Runtime artifact filename must be a simple filename: $filename"
                }
                val configuration = project.configurations.detachedConfiguration(project.dependencies.create(coordinate))
                configuration.isTransitive = false
                NativeRuntimeAttributes.configure(project, configuration, target.konanTarget.name)
                configuration to filename
            }
            val runtimeConfiguration = project.configurations.create("${target.name}NativeApplicationRuntime") {
                isCanBeConsumed = false
                isCanBeResolved = true
                isTransitive = false
                defaultDependencies {
                    runtime.dependencies.get().forEach { coordinate -> add(project.dependencies.create(coordinate)) }
                }
            }
            NativeRuntimeAttributes.configure(project, runtimeConfiguration, target.konanTarget.name)
            target.binaries.withType(Executable::class.java).configureEach {
                val binary = this
                if (target.konanTarget.name == "mingw_x64" && (application.desktop.enabled || application.skikoWindowEnabled.get())) {
                    // Keep Kotlin's main/CRT initialization while asking Windows to launch a GUI process.
                    binary.linkerOpts("-Wl,--subsystem,windows", "-Wl,--entry,mainCRTStartup")
                }
                val suffix = target.name.replaceFirstChar(Char::uppercase) + binary.name.replaceFirstChar(Char::uppercase)
                val desktop = application.desktop
                if (desktop.enabled) desktop.validate()
                val executableDirectory = NativeDesktopPackaging.executableDirectory(desktop, target.konanTarget.name)
                val resourceDirectory = NativeDesktopPackaging.resourceDirectory(desktop, target.konanTarget.name)
                val executablePath = listOf(executableDirectory, binary.outputFile.name).filter { it.isNotEmpty() }.joinToString("/")
                val composeResources = ComposeApplicationResources.register(project, target, binary, suffix)
                val symbolRecord = if (binary.buildType == NativeBuildType.RELEASE) project.layout.buildDirectory.file("nativeSymbols/${target.name}/${binary.name}-distribution.properties") else null
                val stage = project.tasks.register("stage$suffix", Sync::class.java) {
                    group = "native application"
                    description = "Stage ${target.konanTarget.name} ${binary.name} with its runtime files"
                    dependsOn(binary.linkTaskProvider)
                    from(project.provider { binary.outputFile }) {
                        into(executableDirectory)
                        filePermissions { unix("rwxr-xr-x") }
                    }
                    from(runtimeConfiguration) { into(executableDirectory) }
                    from(runtime.files) { into(executableDirectory) }
                    renamedArtifacts.forEach { [configuration, filename] ->
                        from(configuration) {
                            into(executableDirectory)
                            rename { filename }
                        }
                    }
                    from(application.resources) { into(resourceDirectory) }
                    if (composeResources != null) from(composeResources) { into(listOf(resourceDirectory, "composeResources").filter { it.isNotEmpty() }.joinToString("/")) }
                    inputs.property("desktop.enabled", desktop.enabled)
                    if (desktop.enabled) {
                        inputs.properties(desktop.metadata().mapKeys { "desktop.${it.key}" })
                        inputs.files(listOfNotNull(desktop.icon(target.konanTarget.name))).withPropertyName("desktopIcon")
                    }
                    duplicatesStrategy = DuplicatesStrategy.FAIL
                    into(project.layout.buildDirectory.dir("nativeApplication/${target.name}/${binary.name}"))
                    if (symbolRecord != null) outputs.file(symbolRecord).withPropertyName("packagedNativeBinaryIdentity")
                    doFirst {
                        require(HostManager.host == target.konanTarget) { "Stage and verify this executable on ${target.konanTarget.name}" }
                        val missing = runtime.files.files.filterNot { file -> file.exists() }
                        require(missing.isEmpty()) { "Missing native runtime files: ${missing.joinToString()}" }
                    }
                    doLast {
                        val staged = destinationDir.resolve(executablePath)
                        NativeDesktopPackaging.finish(destinationDir, staged, target.konanTarget.name, desktop)
                        if (symbolRecord != null) NativeReleaseSymbols.recordDistribution(staged, symbolRecord.get().asFile)
                    }
                }
                val run = project.tasks.register("run$suffix", RunNativeApplication::class.java) {
                    group = "native application"
                    dependsOn(stage)
                    distribution.set(project.layout.dir(stage.map { task -> task.destinationDir }))
                    executableName.set(executablePath)
                    arguments.set(application.arguments)
                    workingDirectory.convention(application.workingDirectory.orElse(distribution))
                }
                if (target.konanTarget == HostManager.host && binary.compilation.name == "main") {
                    application.hostRuns.getOrPut(binary.buildType) { mutableListOf() }.add(run)
                }
                val archive = project.tasks.register("package$suffix", Zip::class.java) {
                    group = "native application"
                    dependsOn(stage)
                    val archiveRoot = when {
                        desktop.enabled && target.konanTarget.name == "macos_arm64" -> null
                        desktop.enabled -> desktop.packageName
                        else -> application.baseName.get()
                    }
                    NativeDesktopPackaging.configureArchive(this, stage.map { task -> task.destinationDir }, executablePath, archiveRoot)
                    archiveBaseName.set(application.baseName)
                    archiveClassifier.set("${target.konanTarget.name}-${binary.buildType.name.lowercase()}")
                    if (!desktop.versionedArchive && binary.buildType == NativeBuildType.RELEASE) archiveVersion.set("")
                    destinationDirectory.set(project.layout.buildDirectory.dir("distributions"))
                    isPreserveFileTimestamps = false
                    isReproducibleFileOrder = true
                }
                if (target.konanTarget == HostManager.host && binary.name == "releaseExecutable") {
                    application.releaseArchive = archive.flatMap { it.archiveFile }
                }
            }
        }
        NativeComposeTasks.configure(project, kotlin)
    }
}
