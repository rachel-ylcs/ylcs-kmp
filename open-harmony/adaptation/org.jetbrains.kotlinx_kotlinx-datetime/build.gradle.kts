import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

apply(plugin = "org.jetbrains.kotlin.plugin.serialization")
version = libs.versions.kotlinxDatetime.get()
val upstream = gradle.extensions.extraProperties.get("rachel.harmony.$name.sources") as File

extensions.configure<KotlinMultiplatformExtension> {
    explicitApi()
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
        optIn.add("kotlin.time.ExperimentalTime")
    }
    sourceSets {
        val commonMain = getByName("commonMain") {
            kotlin.srcDir(upstream.resolve("common/src"))
            dependencies { compileOnly(libs.kotlinx.serialization.core) }
        }
        val commonKotlinMain = create("commonKotlinMain") {
            dependsOn(commonMain)
            kotlin.srcDir(upstream.resolve("commonKotlin/src"))
            dependencies { api(libs.kotlinx.serialization.core) }
        }
        val tzfileMain = create("tzfileMain") {
            dependsOn(commonKotlinMain)
            kotlin.srcDir(upstream.resolve("tzfile/src"))
        }
        getByName("harmonyMain").dependsOn(tzfileMain)
    }
}
