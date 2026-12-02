import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

apply(plugin = "org.jetbrains.kotlin.plugin.serialization")
version = libs.versions.json.get()
val upstream = gradle.extensions.extraProperties.get("rachel.harmony.$name.sources") as File

extensions.configure<KotlinMultiplatformExtension> {
    explicitApi()
    compilerOptions.optIn.addAll(
        "kotlinx.serialization.internal.CoreFriendModuleApi",
        "kotlinx.serialization.json.internal.JsonFriendModuleApi"
    )
    sourceSets.getByName("commonMain") {
        kotlin.srcDir(upstream.resolve("commonMain/src"))
        dependencies {
            api(libs.kotlinx.json)
            implementation(libs.kotlinx.io)
        }
    }
}
