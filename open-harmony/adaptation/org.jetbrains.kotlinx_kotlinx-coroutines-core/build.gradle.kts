import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.NATIVE_COMPILER_PLUGIN_CLASSPATH_CONFIGURATION_NAME

version = libs.versions.coroutines.get()
val upstream = gradle.extensions.extraProperties.get("rachel.harmony.$name.sources") as File
val kotlinVersion = libs.versions.kotlin.get()
dependencies.add(NATIVE_COMPILER_PLUGIN_CLASSPATH_CONFIGURATION_NAME, "org.jetbrains.kotlin:kotlin-atomicfu-compiler-plugin-embeddable:$kotlinVersion")

extensions.configure<KotlinMultiplatformExtension> {
    explicitApi()
    compilerOptions {
        freeCompilerArgs.addAll("-progressive", "-Xexpect-actual-classes", "-Xdont-warn-on-error-suppression")
        optIn.addAll(
            "kotlin.ExperimentalMultiplatform",
            "kotlin.experimental.ExperimentalTypeInference",
            "kotlin.experimental.ExperimentalNativeApi",
            "kotlin.native.concurrent.ObsoleteWorkersApi",
            "kotlinx.cinterop.ExperimentalForeignApi",
            "kotlinx.cinterop.UnsafeNumber",
            "kotlinx.coroutines.DelicateCoroutinesApi",
            "kotlinx.coroutines.ExperimentalCoroutinesApi",
            "kotlinx.coroutines.FlowPreview",
            "kotlinx.coroutines.InternalCoroutinesApi",
            "kotlinx.coroutines.ObsoleteCoroutinesApi"
        )
    }

    sourceSets {
        val commonMain = getByName("commonMain") {
            kotlin.srcDir(upstream.resolve("common/src"))
            dependencies {
                compileOnly(libs.kotlinx.atomicfu)
            }
        }
        val concurrentMain = create("concurrentMain") {
            dependsOn(commonMain)
            kotlin.srcDir(upstream.resolve("concurrent/src"))
        }
        val nativeMain = create("nativeMain") {
            dependsOn(concurrentMain)
            kotlin.srcDir(upstream.resolve("native/src"))
            dependencies {
                api(libs.kotlinx.atomicfu)
            }
        }
        val nativeOtherMain = create("nativeOtherMain") {
            dependsOn(nativeMain)
            kotlin.srcDir(upstream.resolve("nativeOther/src"))
        }
        getByName("harmonyMain") {
            dependsOn(nativeOtherMain)
            kotlin.srcDir("src/harmonyMain/kotlin")
        }
    }
}
