import groovy.json.JsonSlurper

plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-gradle-plugin`
    `maven-publish`
}

group = "love.yinlin.native"
version = libs.versions.rachel.get()

kotlin {
    jvmToolchain(25)
    // The bridge and Rachel templates each embed the binary tooling.
    sourceSets.main { kotlin.srcDirs("../public-plugin/src/nativeBinary/kotlin", "../public-plugin/src/nativeForwardDeclarationsIde/kotlin") }
}

val settingsSource = sourceSets.create("settings")

dependencies {
    add(settingsSource.compileOnlyConfigurationName, gradleApi())
    add(settingsSource.compileOnlyConfigurationName, gradleKotlinDsl())
    implementation(libs.gradle.plugin.kotlin)
    compileOnly("org.jetbrains.kotlin:kotlin-gradle-plugin-idea:${libs.versions.kotlin.get()}")
    implementation(project(":adaptation-registry"))
    compileOnly(libs.gradle.plugin.compose)
}

val writeCompatibility = tasks.register<WriteProperties>("writeCompatibility") {
    destinationFile.set(layout.buildDirectory.file("generated/compatibility/rachel-native-bridge.properties"))
    property("skiko.upstream.version", libs.versions.skiko.get())
    val portVersion = gradle.extensions.extraProperties.get("rachel.adaptation.native.version") as String
    property("skiko.port.module", "love.yinlin.adaptation.native.org.jetbrains.skiko:skiko:$portVersion")
    property("skiko.skottie.module", "love.yinlin.adaptation.native.org.jetbrains.skiko:skiko-skottie:$portVersion")
    property("sdl.version", libs.versions.sdl.get())
    val composeSpec = rootProject.file("../native-compose/upstream/compose.json")
    inputs.file(composeSpec)
    val compose = JsonSlurper().parse(composeSpec) as Map<*, *>
    val composeModules = compose["modules"] as Map<*, *>
    val catalog = project.extensions.getByType<org.gradle.api.artifacts.VersionCatalogsExtension>().named("libs")
    property("compose.upstream.version", catalog.findVersion("cmp").get().requiredVersion)
    property("compose.ui.modules", composeModules.keys.joinToString(","))
    @Suppress("UNCHECKED_CAST")
    val genericPorts = gradle.extensions.extraProperties.get("rachel.native.genericMavenPorts") as Map<String, List<String>>
    property("generic.port.version", portVersion)
    genericPorts.forEach { (coordinate, route) -> property("generic.$coordinate", route.joinToString(",")) }
    for ((artifact, value) in composeModules) {
        val module = value as Map<*, *>
        val upstreamGroup = (module["upstreamGroup"] ?: "org.jetbrains.compose.${module["family"] ?: "ui"}") as String
        property("compose.$artifact.upstream", "$upstreamGroup:$artifact")
        property("compose.$artifact.upstream.version", catalog.findVersion((module["versionRef"] ?: "cmp") as String).get().requiredVersion)
        property("compose.$artifact.module", "love.yinlin.adaptation.native.$upstreamGroup:$artifact:$portVersion")
        property("compose.$artifact.targets", (module["redirectTargets"] as List<*>).joinToString(","))
        property("compose.$artifact.metadata.targets", (module["metadataTargets"] as List<*>).joinToString(","))
    }
}
tasks.processResources { from(writeCompatibility) }

val settingsJar = tasks.register<Jar>("settingsJar") {
    description = "Repository Settings classes without the Kotlin Gradle Plugin runtime"
    archiveClassifier.set("settings")
    from(settingsSource.output)
}
configurations.create("settingsElements") {
    isCanBeConsumed = true
    isCanBeResolved = false
    outgoing.artifact(settingsJar)
}
gradlePlugin {
    plugins {
        create("nativeBridge") {
            id = libs.plugins.nativeBridge.get().pluginId
            implementationClass = "love.yinlin.nativebridge.NativeBridgePlugin"
            displayName = "Rachel Native Bridge"
            description = "Target-specific Native dependency routing and executable distributions"
        }
    }
}

publishing {
    repositories {
        maven {
            name = "LocalVerification"
            url = uri(rootProject.layout.buildDirectory.dir("native-bridge-repository"))
        }
    }
}
