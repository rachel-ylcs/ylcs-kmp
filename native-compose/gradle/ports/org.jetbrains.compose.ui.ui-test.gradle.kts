plugins {
    kotlin("multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("love.yinlin.native-bridge")
    `maven-publish`
}

kotlin {
    compilerOptions.optIn.addAll("androidx.compose.ui.InternalComposeUiApi", "androidx.compose.ui.ExperimentalComposeUiApi", "kotlin.experimental.ExperimentalNativeApi")
    sourceSets {
        commonMain.dependencies {
            api(project(":ui"))
            api(libs.compose.runtime.asProvider())
            api(libs.kotlinx.coroutines.asProvider())
            api(libs.kotlinx.coroutines.test)
            implementation(libs.androidx.collection)
            implementation(libs.kotlinx.atomicfu)
        }
        getByName("skikoMain").dependencies {
            implementation(nativeBridge.port(libs.skiko))
        }
    }
}
