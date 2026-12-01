import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

apply(plugin = "org.jetbrains.kotlin.plugin.serialization")

extensions.configure<KotlinMultiplatformExtension> {
    sourceSets.getByName("harmonyMain").dependencies {
        implementation(project(":runtime"))
        implementation(libs.kotlinx.coroutines)
        implementation(libs.kotlinx.datetime)
        implementation(libs.kotlinx.io)
        implementation(libs.kotlinx.json)
    }
    (targets.getByName("ohosArm64") as KotlinNativeTarget).binaries.sharedLib {
        baseName = "rachel_ohos_probe"
    }
}
