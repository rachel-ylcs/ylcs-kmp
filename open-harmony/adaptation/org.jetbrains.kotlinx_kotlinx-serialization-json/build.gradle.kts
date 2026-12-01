import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

apply(plugin = "org.jetbrains.kotlin.plugin.serialization")
version = libs.versions.kotlinxSerialization.get()
val upstream = gradle.extensions.extraProperties.get("rachel.harmony.$name.sources") as File

extensions.configure<KotlinMultiplatformExtension> {
    explicitApi()
    compilerOptions {
        progressiveMode.set(true)
        freeCompilerArgs.add("-Xexpect-actual-classes")
        optIn.addAll(
            "kotlin.ExperimentalMultiplatform",
            "kotlin.ExperimentalSubclassOptIn",
            "kotlinx.serialization.InternalSerializationApi",
            "kotlinx.serialization.SealedSerializationApi",
            "kotlinx.serialization.internal.CoreFriendModuleApi",
            "kotlinx.serialization.json.internal.JsonFriendModuleApi"
        )
    }
    sourceSets {
        val commonMain = getByName("commonMain") {
            kotlin.srcDir(upstream.resolve("commonMain/src"))
            dependencies { api(libs.kotlinx.serialization.core) }
        }
        val nativeMain = create("nativeMain") {
            dependsOn(commonMain)
            kotlin.srcDir(upstream.resolve("nativeMain/src"))
        }
        getByName("harmonyMain").dependsOn(nativeMain)
    }
}
