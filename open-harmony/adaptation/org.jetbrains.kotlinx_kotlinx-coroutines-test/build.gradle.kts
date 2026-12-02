import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.NATIVE_COMPILER_PLUGIN_CLASSPATH_CONFIGURATION_NAME

version = libs.versions.coroutines.get()
val upstream = gradle.extensions.extraProperties.get("rachel.harmony.$name.sources") as File
val kotlinVersion = libs.versions.kotlin.get()
dependencies.add(NATIVE_COMPILER_PLUGIN_CLASSPATH_CONFIGURATION_NAME, "org.jetbrains.kotlin:kotlin-atomicfu-compiler-plugin-embeddable:$kotlinVersion")

extensions.configure<KotlinMultiplatformExtension> {
    explicitApi()
    compilerOptions {
        freeCompilerArgs.addAll("-Xexpect-actual-classes", "-Xdont-warn-on-error-suppression")
        optIn.addAll(
            "kotlin.ExperimentalMultiplatform",
            "kotlinx.coroutines.DelicateCoroutinesApi",
            "kotlinx.coroutines.ExperimentalCoroutinesApi",
            "kotlinx.coroutines.InternalCoroutinesApi",
            "kotlinx.coroutines.ObsoleteCoroutinesApi"
        )
    }
    sourceSets {
        val commonMain = getByName("commonMain") {
            kotlin.srcDir(upstream.resolve("common/src"))
            dependencies {
                api(libs.kotlinx.coroutines)
                compileOnly(libs.kotlinx.atomicfu)
            }
        }
        val nativeMain = create("nativeMain") {
            dependsOn(commonMain)
            kotlin.srcDir(upstream.resolve("native/src"))
            dependencies { implementation(libs.kotlinx.atomicfu) }
        }
        getByName("harmonyMain").dependsOn(nativeMain)
    }
}
