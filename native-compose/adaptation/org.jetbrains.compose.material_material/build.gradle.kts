plugins {
    kotlin("multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("love.yinlin.native-bridge")
    `maven-publish`
}

nativeBridge { skikoTests() }

kotlin {
    compilerOptions.optIn.addAll("androidx.compose.foundation.ExperimentalFoundationApi", "androidx.compose.animation.ExperimentalAnimationApi", "kotlin.experimental.ExperimentalNativeApi")
    sourceSets.commonMain.dependencies {
        api(libs.compose.runtime)
        api(project(":foundation"))
        api(project(":foundation-layout"))
        api(project(":material-ripple"))
        api(project(":ui"))
        api(project(":ui-text"))
        implementation(project(":animation"))
        implementation(project(":animation-core"))
        implementation(project(":ui-util"))
    }
}
