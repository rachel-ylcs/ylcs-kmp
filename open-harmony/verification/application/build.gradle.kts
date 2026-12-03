import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType
import org.jetbrains.compose.ComposeExtension
import org.jetbrains.compose.resources.ResourcesExtension

apply(plugin = "org.jetbrains.kotlin.plugin.serialization")
apply(plugin = "org.jetbrains.compose")

val vendor = gradle.extensions.extraProperties.get("rachel.harmony.vendor") as File
val cmp = libs.versions.cmp.get()
val resourceFixture = tasks.register<Sync>("prepareHarmonyResourceFixture") {
    from(layout.projectDirectory.dir("src/harmonyMain/composeResources"))
    from(vendor.resolve("compose-resources-sources/$cmp/components/resources/library/src/commonTest/resources/Workbench-Regular.ttf")) {
        into("font")
    }
    into(layout.buildDirectory.dir("resource-fixture"))
}
extensions.configure<ComposeExtension> {
    extensions.configure<ResourcesExtension> {
        packageOfResClass = "love.yinlin.harmony.verification.resources"
        generateResClass = always
        customDirectory("harmonyMain", layout.dir(resourceFixture.map { it.destinationDir }))
    }
}

extensions.configure<KotlinMultiplatformExtension> {
    compilerOptions.freeCompilerArgs.add("-Xcollection-literals")
    sourceSets.getByName("harmonyMain").dependencies {
        implementation(libs.kotlinx.coroutines)
        implementation(libs.compose.runtime)
        implementation(libs.compose.ui)
        implementation(libs.compose.resources)
        implementation(libs.compose.foundation.layout)
        implementation(libs.compose.animation)
        implementation(libs.compose.animation.graphics)
        implementation(libs.compose.foundation)
        implementation(libs.compose.material)
        implementation(libs.compose.material3)
        implementation(libs.compose.material3.windowSizeClass)
        implementation(libs.compose.material3.adaptive)
        implementation(libs.compose.material3.adaptive.layout)
        implementation(libs.compose.material3.adaptive.navigation)
        implementation(libs.compose.material3.adaptive.navigation3)
        implementation(libs.compose.material3.adaptive.navigation.suite)
        implementation(libs.androidx.navigation3)
        implementation(libs.skiko)
    }
    val target = targets.getByName("ohosArm64") as KotlinNativeTarget
    target.binaries.sharedLib(listOf(NativeBuildType.DEBUG)) {
        baseName = "rachel_ohos_probe"
    }
    tasks.register<Sync>("prepareHarmonyHapResources") {
        from(target.compilations.getByName("main").defaultSourceSet.resources)
        into(layout.buildDirectory.dir("hap-resources"))
    }
}
