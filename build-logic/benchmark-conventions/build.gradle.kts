plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-gradle-plugin`
}

group = "love.yinlin"
version = libs.versions.rachel.get()

dependencies {
    implementation(kotlin("stdlib"))
    compileOnly(project(":public-plugin"))
    compileOnly(libs.gradle.plugin.benchmark)
    compileOnly(libs.gradle.plugin.composeCompiler)
    compileOnly(libs.gradle.plugin.kotlin.api)
    compileOnly(libs.gradle.plugin.kotlin) { isTransitive = false }
}

kotlin { jvmToolchain(25) }

gradlePlugin {
    isAutomatedPublishing = false
    plugins {
        create("benchmark") {
            id = "ylcs.benchmark"
            implementationClass = "love.yinlin.benchmark.BenchmarkPlugin"
            displayName = "Rachel benchmark conventions"
            description = "Maintainer-only benchmark module conventions built on kotlinx-benchmark"
        }
    }
}
