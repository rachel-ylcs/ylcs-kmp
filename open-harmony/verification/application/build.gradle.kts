import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

apply(plugin = "org.jetbrains.kotlin.plugin.serialization")

@Suppress("UNCHECKED_CAST")
val androidx = gradle.extensions.extraProperties.get("rachel.harmony.androidx") as Map<String, String>
val vendor = gradle.extensions.extraProperties.get("rachel.harmony.vendor") as File

extensions.configure<KotlinMultiplatformExtension> {
    compilerOptions.freeCompilerArgs.add("-Xcollection-literals")
    sourceSets.getByName("harmonyMain").kotlin.srcDir(vendor.resolve("tls-fixture/kotlin"))
    sourceSets.getByName("harmonyMain").dependencies {
        implementation(project(":runtime"))
        implementation(libs.kotlinx.coroutines)
        implementation(libs.kotlinx.coroutines.test)
        implementation(libs.kotlinx.datetime)
        implementation(libs.kotlinx.io)
        implementation(libs.kotlinx.json)
        implementation(libs.compose.runtime)
        implementation(libs.compose.runtime.saveable)
        implementation(libs.compose.runtime.retain)
        implementation(libs.compose.ui)
        implementation(libs.skiko)
        implementation("org.jetbrains.kotlinx:kotlinx-serialization-json-io:${libs.versions.json.get()}")
        implementation(libs.ktor.client)
        implementation(libs.ktor.cio)
        implementation(libs.ktor.client.negotiation)
        implementation(libs.ktor.client.encoding)
        implementation(libs.ktor.client.websockets)
        implementation(libs.ktor.json)
        androidx.forEach { (coordinate, version) -> implementation("$coordinate:$version") }
    }
    (targets.getByName("ohosArm64") as KotlinNativeTarget).binaries.sharedLib {
        baseName = "rachel_ohos_probe"
    }
}
