import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType

plugins {
    id("love.yinlin.harmony-application")
}
apply(plugin = "org.jetbrains.kotlin.multiplatform")
apply(plugin = "org.jetbrains.kotlin.plugin.compose")

harmonyApplication {
    napiModule.set("rachel_example_napi")
}

repositories {
    (gradle.extensions.extraProperties.get("rachel.harmony.mirror") as? String)?.let { maven("$it/central") }
    mavenCentral()
}

extensions.configure<KotlinMultiplatformExtension> {
    compilerOptions.optIn.addAll(
        "androidx.compose.ui.InternalComposeUiApi",
        "androidx.compose.ui.ExperimentalComposeUiApi",
        "kotlin.experimental.ExperimentalNativeApi",
        "kotlinx.cinterop.ExperimentalForeignApi",
        "kotlinx.coroutines.InternalCoroutinesApi",
        "org.jetbrains.skiko.InternalSkikoApi",
    )
    sourceSets.getByName("harmonyMain").dependencies {
        implementation(project(":harmony-app-feature"))
        implementation(libs.kotlinx.coroutines)
        implementation(libs.compose.foundation)
        implementation(libs.compose.foundation.layout)
        implementation(libs.compose.runtime)
        implementation(libs.compose.ui)
        implementation(libs.compose.ui.graphics)
        implementation(libs.compose.ui.text)
        implementation(libs.compose.ui.unit)
        implementation(libs.compose.ui.geometry)
        implementation(libs.skiko)
    }
    val harmony = targets.getByName("ohosArm64") as KotlinNativeTarget
    harmony.binaries.sharedLib(listOf(NativeBuildType.DEBUG)) {
        baseName = "rachel_harmony_example"
    }
}
