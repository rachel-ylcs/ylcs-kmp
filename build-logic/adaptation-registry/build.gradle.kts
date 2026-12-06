import java.security.MessageDigest

plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-gradle-plugin`
    `maven-publish`
}

group = "love.yinlin"
version = libs.versions.rachel.get()

kotlin { jvmToolchain(25) }

dependencies { implementation(libs.gradle.tomlj) }

val upstream = rootProject.layout.projectDirectory.dir("../open-harmony/upstream")
val nativePatch = upstream.file("patches/kotlin-ohos-arm64.patch")
val compatibility = tasks.register<WriteProperties>("writeHarmonyCompatibility") {
    destinationFile.set(layout.buildDirectory.file("generated/compatibility/rachel-harmony-toolchain.properties"))
    property("rachel", libs.versions.rachel.get())
    property("kotlin", libs.versions.kotlin.get())
    property("release", gradle.extensions.extraProperties.get("rachel.adaptation.harmony.version") as String)
    @Suppress("UNCHECKED_CAST")
    val ports = gradle.extensions.extraProperties.get("rachel.harmony.mavenPorts") as Map<String, Pair<String, String>>
    ports.forEach { (coordinate, route) -> property("maven.$coordinate", "${route.first} ${route.second}") }
    val patchHash = providers.fileContents(nativePatch).asBytes.map { bytes ->
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
    property("patch.sha256", patchHash)
}
tasks.processResources {
    from(compatibility)
}

gradlePlugin {
    plugins {
        create("adaptationSettings") {
            id = "love.yinlin.adaptation.settings"
            implementationClass = "love.yinlin.adaptation.AdaptationSettingsPlugin"
        }
        create("harmonyBridgeSettings") {
            id = "love.yinlin.harmony-bridge.settings"
            implementationClass = "love.yinlin.adaptation.HarmonyBridgeSettingsPlugin"
            displayName = "Rachel OpenHarmony Toolchain Settings"
            description = "Select an isolated OpenHarmony Kotlin toolchain for a Gradle build"
        }
    }
}
