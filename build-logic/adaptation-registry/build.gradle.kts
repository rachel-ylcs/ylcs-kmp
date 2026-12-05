plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-gradle-plugin`
    `maven-publish`
}

group = "love.yinlin"
version = libs.versions.rachel.get()

kotlin { jvmToolchain(25) }

dependencies { implementation(libs.gradle.tomlj) }

gradlePlugin {
    plugins {
        create("adaptationSettings") {
            id = "love.yinlin.adaptation.settings"
            implementationClass = "love.yinlin.adaptation.AdaptationSettingsPlugin"
        }
    }
}
