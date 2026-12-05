import love.yinlin.adaptation.AdaptationModules

pluginManagement {
    includeBuild("../../build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins { id("love.yinlin.adaptation.settings") }

rootProject.name = "harmony-verification"
apply(from = "../gradle/ports.settings.gradle.kts")

val harmony = gradle.extensions.extraProperties
dependencyResolutionManagement {
    repositories {
        (harmony.get("rachel.harmony.mirror") as? String)?.let {
            maven("$it/central")
            maven("$it/google")
        }
        google()
        mavenCentral()
    }
}
val appDirectory = settingsDir.resolve("../../ylcs-app/harmony-app").canonicalFile
if (harmony.has("rachel.harmony.modules")) {
    @Suppress("UNCHECKED_CAST")
    val ports = harmony.get("rachel.harmony.modules") as Map<String, String>
    @Suppress("UNCHECKED_CAST")
    val androidx = harmony.get("rachel.harmony.androidx") as Map<String, String>
    @Suppress("UNCHECKED_CAST")
    val compose = harmony.get("rachel.harmony.composeMavenModules") as Map<String, Pair<String, String>>
    @Suppress("UNCHECKED_CAST")
    val versions = harmony.get("rachel.adaptation.harmony.versions") as Map<String, String>
    val kotlinVersions = mapOf("atomicfu" to "atomicfu", "kotlinx-datetime" to "datetime", "kotlinx-coroutines" to "coroutines",
        "kotlinx-io" to "io", "kotlinx-serialization" to "json")
    val sources = extensions.getByType<AdaptationModules>()
    for ((name, upstream) in ports) {
        val key = when {
            upstream.startsWith("org.jetbrains.kotlinx:") -> kotlinVersions.entries.single { name == it.key || name.startsWith("${it.key}-") }.value
            upstream.startsWith("io.ktor:") -> "ktor"
            upstream == "org.jetbrains.skiko:skiko" -> "skiko"
            else -> "cmp"
        }
        val version = androidx[upstream] ?: compose[name]?.second ?: versions.getValue(key)
        sources.project(upstream, version, ":$name", "ohos_arm64")
    }
    for ((requested, name) in mapOf("runtime" to "compose-runtime", "runtime-saveable" to "runtime-saveable")) {
        sources.project("org.jetbrains.compose.runtime:$requested", versions.getValue("cmp"), ":$name", "ohos_arm64")
    }
    sources.supplied("org.jetbrains.kotlin:kotlin-native-platform")
    @Suppress("UNCHECKED_CAST")
    val ktor = harmony.get("rachel.harmony.ktorModules") as List<String>
    ktor.forEach { sources.supplied("io.ktor:${it.substringAfterLast('/')}") }
    sources.generatedDirectory((harmony.get("rachel.harmony.workspace") as File).resolve("adaptations").path)
    sources.directory("../../ylcs-adaptation", "../../libs.versions.toml")
    include("application")
    project(":application").projectDir = settingsDir.resolve("../smoke/application").canonicalFile
    if (gradle.parent == null) {
        apply(from = "../gradle/sdk.settings.gradle.kts")
        include("harmony-app", "harmony-app-feature", ":ylcs-module:core")
        project(":ylcs-module").projectDir = settingsDir.resolve("../../ylcs-module").canonicalFile
        project(":ylcs-module:core").projectDir = project(":ylcs-module").projectDir.resolve("core")
        project(":harmony-app").apply {
            projectDir = appDirectory
            buildFileName = settingsDir.resolve("harmony-app.gradle.kts").relativeTo(projectDir).path
        }
        project(":harmony-app-feature").projectDir = appDirectory.resolve("feature")
    }
}
else if (harmony.get("rachel.harmony.enabled") == false) {
    rootProject.buildFileName = "jvm.gradle.kts"
    include("harmony-app-feature")
    project(":harmony-app-feature").projectDir = appDirectory.resolve("feature")
}
