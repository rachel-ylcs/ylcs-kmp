plugins {
    alias(libs.plugins.kotlinMultiplatform) apply false
    id("love.yinlin.rachel") apply false
}

subprojects {
    layout.buildDirectory.set(rootDir.parentFile.resolve("build/verification-jvm/$name"))
}
