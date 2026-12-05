plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-gradle-plugin`
    `maven-publish`
}

group = "love.yinlin"
version = libs.versions.rachel.get()

kotlin { jvmToolchain(25) }

dependencies {
    implementation(localGroovy())
    compileOnly(libs.gradle.plugin.kotlin)
    compileOnly(libs.gradle.plugin.dokka)
}

gradlePlugin {
    plugins {
        create("adaptation") {
            id = "love.yinlin.adaptation"
            implementationClass = "love.yinlin.adaptation.AdaptationPlugin"
        }
    }
}
