plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-gradle-plugin`
    `maven-publish`
}

group = "love.yinlin"
version = libs.versions.rachel.get()

kotlin {
    jvmToolchain(25)
}

dependencies {
    compileOnly(libs.gradle.plugin.kotlin)
    compileOnly("org.jetbrains.kotlin:kotlin-gradle-plugin-idea:${libs.versions.kotlin.get()}")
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
