package love.yinlin.gradle

import org.gradle.api.Project
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet
import org.jetbrains.kotlin.gradle.plugin.KotlinTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.konan.target.Family
import kotlin.properties.PropertyDelegateProvider
import kotlin.properties.ReadOnlyProperty

class KotlinMultiplatformSourceSetsScope internal constructor(
    private val project: Project,
    private val extension: KotlinMultiplatformExtension
) {
    class Source internal constructor(internal val name: String)

    val commonMain = Source("commonMain")
    val commonTest = Source("commonTest")
    val androidMain = Source("androidMain")
    val androidTest = Source("androidTest")
    val iosMain = Source("iosMain")
    val iosTest = Source("iosTest")
    val harmonyMain = Source("harmonyMain")
    val harmonyTest = Source("harmonyTest")
    val desktopMain = Source("desktopMain")
    val desktopTest = Source("desktopTest")
    val jsMain = Source("jsMain")
    val jsTest = Source("jsTest")
    val wasmJsMain = Source("wasmJsMain")
    val wasmJsTest = Source("wasmJsTest")
    val windowsMain = Source("windowsMain")
    val windowsTest = Source("windowsTest")
    val linuxMain = Source("linuxMain")
    val linuxTest = Source("linuxTest")
    val macosMain = Source("macosMain")
    val macosTest = Source("macosTest")
    val appleMain = Source("appleMain")
    val appleTest = Source("appleTest")
    val nativeDesktopMain = Source("nativeDesktopMain")
    val nativeDesktopTest = Source("nativeDesktopTest")
    val nativeMain = Source("nativeMain")
    val nativeTest = Source("nativeTest")
    val webMain = Source("webMain")
    val webTest = Source("webTest")
    val jvmMain = Source("jvmMain")
    val jvmTest = Source("jvmTest")
    val skikoMain = Source("skikoMain")
    val skikoTest = Source("skikoTest")
    val clientMain = Source("clientMain")
    val clientTest = Source("clientTest")
    val posixMain = Source("posixMain")
    val posixTest = Source("posixTest")
    val pcMain = Source("pcMain")
    val pcTest = Source("pcTest")
    val cppMain = Source("cppMain")
    val cinteropMain = Source("cinteropMain")
    val cinteropTest = Source("cinteropTest")

    private val declarations = linkedMapOf<String, Declaration>()

    private class Declaration {
        val parents = linkedSetOf<String>()
        val actions = mutableListOf<KotlinSourceSet.() -> Unit>()
    }

    operator fun Source.invoke(vararg parents: Source, block: KotlinSourceSet.() -> Unit = {}) {
        require(parents.all { name.endsWith("Main") == it.name.endsWith("Main") }) {
            "${project.path}: $name cannot inherit across Main and Test"
        }
        val declaration = declarations.getOrPut(name, ::Declaration)
        for (parent in parents) {
            declaration.parents.add(parent.name)
            declarations.getOrPut(parent.name, ::Declaration)
        }
        declaration.actions.add(block)
    }

    fun create(
        vararg parents: Source,
        block: KotlinSourceSet.() -> Unit = {}
    ): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, Source>> = PropertyDelegateProvider { _, property ->
        val source = Source(property.name)
        require(source.name.endsWith("Main") || source.name.endsWith("Test")) {
            "${project.path}: ${source.name} must end in Main or Test"
        }
        require(source.name.removeSuffix("Main").removeSuffix("Test") !in platformGroups && source.name !in specialSources) {
            "${project.path}: ${source.name} is a preset source set"
        }
        source(*parents, block = block)
        ReadOnlyProperty { _, _ -> source }
    }

    internal fun configure() {
        val targets = extension.targets.mapNotNull { target -> target.platform()?.let { target to it } }
        val platforms = targets.map { it.second }.toSet()
        val mainNames = activeNames("Main", platformGroups.keys.map { "${it}Main" })
        val mainGraph = graph(mainNames, platforms, "Main")
        connect(targets, mainNames, mainGraph, "Main")

        val testCandidates = platformGroups.keys.map { "${it}Test" } +
            mainNames.filter { it !in specialSources || it == "cinteropMain" }.map { it.removeSuffix("Main") + "Test" }
        val testNames = activeNames("Test", testCandidates)
        val testGraph = graph(testNames, platforms, "Test")
        for ((name, parents) in testGraph) {
            for (parent in mirroredParents(name, mainGraph, testNames)) {
                if (!isPresetParent(name, parent, "Test")) parents.add(parent)
            }
        }
        connect(targets, testNames, testGraph, "Test")
    }

    private fun activeNames(suffix: String, candidates: Iterable<String>): Set<String> {
        val names = declarations.keys.filterTo(linkedSetOf()) { it.endsWith(suffix) }
        names.add("common$suffix")
        names.addAll(candidates.filter { project.file("src/$it").isDirectory })
        return names
    }

    private fun graph(names: Set<String>, platforms: Set<String>, suffix: String): Map<String, LinkedHashSet<String>> {
        val common = "common$suffix"
        return (names + platforms.map { "$it$suffix" }).associateWith { name ->
            val parents = declarations[name]?.parents.orEmpty().toCollection(linkedSetOf())
            val candidates = names.filter { isPresetParent(name, it, suffix) }
            parents.addAll(candidates.filter { parent -> candidates.none { isPresetParent(it, parent, suffix) } })
            if (name != common && parents.isEmpty()) parents.add(common)
            parents
        }
    }

    private fun isPresetParent(child: String, parent: String, suffix: String): Boolean {
        val childPlatforms = platformGroups[child.removeSuffix(suffix)] ?: return false
        val parentPlatforms = platformGroups[parent.removeSuffix(suffix)] ?: return false
        return parentPlatforms.size > childPlatforms.size && parentPlatforms.containsAll(childPlatforms)
    }

    private fun mirroredParents(
        test: String,
        mainGraph: Map<String, Set<String>>,
        testNames: Set<String>
    ): Set<String> {
        val visited = mutableSetOf<String>()
        val parents = linkedSetOf<String>()
        val pending = ArrayDeque(mainGraph[test.removeSuffix("Test") + "Main"].orEmpty())
        while (pending.isNotEmpty()) {
            val main = pending.removeFirst()
            if (!visited.add(main)) continue
            val candidate = main.removeSuffix("Main") + "Test"
            if (candidate in testNames) parents.add(candidate)
            else pending.addAll(mainGraph[main].orEmpty())
        }
        return parents
    }

    private fun connect(
        targets: List<Pair<KotlinTarget, String>>,
        names: Set<String>,
        graph: Map<String, Set<String>>,
        suffix: String
    ) {
        val common = "common$suffix"
        val configured = mutableSetOf<String>()
        val sourceSets = extension.sourceSets
        val resolved = mutableMapOf<String, KotlinSourceSet>()
        val connected = mutableSetOf<Pair<String, String>>()

        fun configureSource(name: String, platform: String, visiting: MutableSet<String>): KotlinSourceSet {
            val group = name.removeSuffix(suffix)
            val allowed = if (group == "cinterop") nativePlatforms else platformGroups[group]
            require(allowed == null || platform in allowed) {
                "${project.path}: $name cannot be used by $platform"
            }
            val source = resolved.getOrPut(name) {
                if (name == "cppMain") project.getCppMain(sourceSets) else sourceSets.maybeCreate(name)
            }
            if ((name to platform) in connected) return source
            check(visiting.add(name)) { "${project.path}: source-set cycle ${visiting.joinToString(" -> ")} -> $name" }
            for (parent in graph[name].orEmpty()) {
                val parentSource = configureSource(parent, platform, visiting)
                if (parentSource !in source.dependsOn) source.dependsOn(parentSource)
            }
            visiting.remove(name)
            connected.add(name to platform)
            if (configured.add(name)) declarations[name]?.actions?.forEach { it(source) }
            return source
        }

        configureSource(common, "", linkedSetOf())
        for ((target, platform) in targets) {
            val compilation = if (suffix == "Main") target.compilations.findByName("main")
                else if (platform == "android") target.compilations.find { it.defaultSourceSet.name == "androidHostTest" }
                else target.compilations.findByName("test")
            val leaf = compilation?.defaultSourceSet ?: continue
            val alias = "$platform$suffix"
            val explicitAndroidTest = alias == "androidTest" && !project.file("src/androidTest").isDirectory
            if (alias in names && !explicitAndroidTest) {
                val source = configureSource(alias, platform, linkedSetOf())
                if (source != leaf && source !in leaf.dependsOn) leaf.dependsOn(source)
            }
            else {
                val parents = graph[alias].orEmpty().ifEmpty { setOf(common) }
                for (parent in parents) {
                    val source = configureSource(parent, platform, linkedSetOf())
                    if (source != leaf && source !in leaf.dependsOn) leaf.dependsOn(source)
                }
                if (alias in names && configured.add(alias)) declarations[alias]?.actions?.forEach { it(leaf) }
            }
        }
    }

    private fun KotlinTarget.platform(): String? = when {
        this is KotlinNativeTarget && konanTarget.family == Family.IOS -> "ios"
        name == "ohosArm64" -> "harmony"
        name in leafPlatforms -> name
        else -> null
    }

    private companion object {
        val nativeDesktopPlatforms = setOf("windows", "linux", "macos")
        val nativePlatforms = nativeDesktopPlatforms + setOf("ios", "harmony")
        val webPlatforms = setOf("js", "wasmJs")
        val leafPlatforms = nativePlatforms + webPlatforms + setOf("android", "desktop")
        val platformGroups = leafPlatforms.associateWith { setOf(it) } + mapOf(
            "apple" to setOf("ios", "macos"),
            "nativeDesktop" to nativeDesktopPlatforms,
            "native" to nativePlatforms,
            "web" to webPlatforms,
            "jvm" to setOf("android", "desktop"),
            "skiko" to leafPlatforms - "android",
            "client" to leafPlatforms - webPlatforms,
            "posix" to setOf("ios", "linux", "macos"),
            "pc" to nativeDesktopPlatforms + "desktop"
        )
        val specialSources = setOf("commonMain", "commonTest", "cppMain", "cinteropMain", "cinteropTest")
    }
}
