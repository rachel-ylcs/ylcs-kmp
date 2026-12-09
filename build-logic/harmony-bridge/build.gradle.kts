plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-gradle-plugin`
    `maven-publish`
}

group = "love.yinlin"
version = libs.versions.rachel.get()

kotlin {
    jvmToolchain(25)
    sourceSets.main { kotlin.srcDir("../public-plugin/src/nativeForwardDeclarationsIde/kotlin") }
}

dependencies {
    compileOnly(libs.gradle.plugin.android) {
        attributes { attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME)) }
    }
    compileOnly(libs.gradle.plugin.kotlin)
    compileOnly("org.jetbrains.kotlin:kotlin-gradle-plugin-idea:${libs.versions.kotlin.get()}")
    compileOnly("org.jetbrains.kotlin:kotlin-klib-commonizer-api:${libs.versions.kotlin.get()}")
    implementation(project(":adaptation-registry"))
}

gradlePlugin {
    plugins {
        create("harmonyBridge") {
            id = "love.yinlin.harmony-bridge"
            implementationClass = "love.yinlin.harmonybridge.HarmonyBridgePlugin"
            displayName = "Rachel OpenHarmony KMP Bridge"
            description = "OpenHarmony ARM64 target registration and dependency routing"
        }
    }
}
