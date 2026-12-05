import groovy.json.JsonSlurper
import love.yinlin.nativebridge.NativeBridgeExtension
import love.yinlin.harmonybridge.HarmonyBridgeExtension
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.attributes.Attribute
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType
import java.util.Properties
import java.util.zip.ZipFile

val kar = gradle.extensions.extraProperties
val harmony = kar.get("kar.platform") == "harmony"
val upstreamRequest = kar.get("kar.upstream") as String
val localUpstream = kar.get("kar.localUpstream") as String
val localProject = kar.get("kar.localProject") as String
val publication = kar.get("kar.publication") as String
val (publishedGroup, artifact, publishedVersion) = publication.split(':')
val repository = kar.get("kar.repository") as File
val target = extensions.getByType<KotlinMultiplatformExtension>()
    .targets.withType<KotlinNativeTarget>().single()
val konanTarget = target.konanTarget.name
val nativeTargetAttribute = Attribute.of("org.jetbrains.kotlin.native.target", String::class.java)

if (harmony) {
    extensions.getByType<HarmonyBridgeExtension>().redirect(upstreamRequest, publication)
}
else {
    extensions.getByType<NativeBridgeExtension>().redirect("kar-probe") {
        upstream.set(upstreamRequest.substringBeforeLast(':'))
        upstreamVersion.set(upstreamRequest.substringAfterLast(':'))
        targets.set(setOf(konanTarget))
        module.set(publication)
    }
}

val mainCompilation = target.compilations.getByName("main")
val platformSourceSet = mainCompilation.defaultSourceSet
platformSourceSet.dependencies {
    implementation(upstreamRequest)
    implementation(project(localProject))
    implementation("$localUpstream:1.0")
}
configurations.configureEach { resolutionStrategy.useGlobalDependencySubstitutionRules = false }

val binaryVerification = if (harmony) {
    target.binaries.sharedLib(listOf(NativeBuildType.DEBUG)) { baseName = "rachel_kar_probe" }
    target.binaries.getSharedLib(NativeBuildType.DEBUG).linkTaskProvider
}
else {
    target.binaries.executable(listOf(NativeBuildType.DEBUG)) {
        baseName = "rachel_kar_probe"
        entryPoint = "love.yinlin.verification.kar.main"
    }
    checkNotNull(target.binaries.getExecutable(NativeBuildType.DEBUG).runTaskProvider)
}

val classpath = configurations.named(mainCompilation.compileDependencyConfigurationName)
val verifyPublication = tasks.register("verifyKarPublication") {
    group = "verification"
    description = "Check the published KAR, independent Maven resolution and selected platform"
    notCompatibleWithConfigurationCache("Inspects the resolved native dependency and its archive")

    doLast {
        val configuration = classpath.get()
        check(configuration.incoming.resolutionResult.root.dependencies.filterIsInstance<ResolvedDependencyResult>().any {
            (it.selected.id as? ProjectComponentIdentifier)?.projectPath == localProject
        }) { "The local probe must resolve as a project dependency" }
        check(configuration.incoming.resolutionResult.root.dependencies.filterIsInstance<ResolvedDependencyResult>().any { dependency ->
            val requested = dependency.requested as? ModuleComponentSelector
            requested != null && "${requested.group}:${requested.module}" == localUpstream &&
                (dependency.selected.id as? ProjectComponentIdentifier)?.projectPath == localProject
        }) { "The bridge did not redirect the separately registered $localUpstream" }
        val requested = configuration.incoming.resolutionResult.root.dependencies.single { dependency ->
            val selector = dependency.requested as? ModuleComponentSelector
            selector != null && "${selector.group}:${selector.module}:${selector.version}" == upstreamRequest
        }
        check(requested is ResolvedDependencyResult) { "The bridge did not resolve $upstreamRequest: $requested" }
        val selected = requested.selected.id
        check(selected is ModuleComponentIdentifier &&
            selected.group == publishedGroup && selected.module == artifact && selected.version == publishedVersion) {
            "Expected Maven publication $publication but resolved ${selected.displayName}"
        }
        check(requested.resolvedVariant.attributes.getAttribute(nativeTargetAttribute) == konanTarget) {
            "Expected $konanTarget but resolved ${requested.resolvedVariant.displayName}"
        }

        val coordinateDir = repository.resolve("${publishedGroup.replace('.', '/')}/$artifact/$publishedVersion")
        val archive = coordinateDir.resolve("$artifact-$publishedVersion.kar.xz")
        val metadata = JsonSlurper().parse(coordinateDir.resolve("$artifact-$publishedVersion.module")) as Map<*, *>
        val variants = metadata["variants"] as List<*>
        check(archive.isFile && variants.filterIsInstance<Map<*, *>>().any { variant ->
            val attributes = variant["attributes"] as? Map<*, *>
            val files = variant["files"] as? List<*>
            attributes?.get(nativeTargetAttribute.name) == konanTarget &&
                files.orEmpty().filterIsInstance<Map<*, *>>().any { it["url"] == archive.name }
        }) { "The $konanTarget Maven variant does not point to ${archive.name}" }
        check(coordinateDir.resolve("$artifact-$publishedVersion.pom").isFile) { "Missing POM for $publication" }

        val klibs = configuration.incoming.artifactView { componentFilter { it == selected } }.files.files
        check(klibs.isNotEmpty() && klibs.all { it.isFile && it.extension == "klib" }) {
            "Expected KGP to transform $publication into target KLIBs: $klibs"
        }
        if (harmony) {
            val hasInterop = klibs.any { klib ->
                ZipFile(klib).use { zip ->
                    val manifest = zip.getEntry("default/manifest") ?: return@use false
                    val properties = Properties().apply { zip.getInputStream(manifest).use(::load) }
                    properties.getProperty("interop") == "true" && properties.getProperty("package") == "love.yinlin.verification.kar.posix"
                }
            }
            check(hasInterop) { "KGP did not extract the probe's POSIX cinterop KLIB for $konanTarget" }
        }
        logger.lifecycle("KAR Maven probe: $upstreamRequest -> ${selected.displayName}, ${requested.resolvedVariant.displayName} ($konanTarget)")
        logger.lifecycle("KAR archive: $archive")
        logger.lifecycle("KGP classpath: ${klibs.joinToString { it.name }}")
    }
}

val ideReport = layout.buildDirectory.file("ide/dependencies/json/${platformSourceSet.name}.json")
tasks.register("verifyKar") {
    group = "verification"
    description = "Verify Maven KAR consumption, native linking, and the IDE dependency model"
    dependsOn(verifyPublication, binaryVerification, "resolveIdeDependencies")
    inputs.file(ideReport)

    doLast {
        val dependencies = JsonSlurper().parse(ideReport.get().asFile) as List<*>
        val probeDependencies = dependencies.filterIsInstance<Map<*, *>>().filter { dependency ->
            (dependency["coordinates"] as? String)?.startsWith(publication) == true
        }
        check(probeDependencies.isNotEmpty() && probeDependencies.any { dependency ->
            val extras = dependency["extras"] as? Map<*, *>
            extras.orEmpty().values.any { value -> value.toString().contains(Regex("""probe[^\s,]*-sources\.jar""")) }
        }) { "The IDE model for ${platformSourceSet.name} does not attach sources from $publication" }
        logger.lifecycle("KAR IDE model: ${platformSourceSet.name} has the published probe sources")
    }
}
