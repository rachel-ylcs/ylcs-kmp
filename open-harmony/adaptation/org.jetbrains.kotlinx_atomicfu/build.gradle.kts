import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

version = libs.versions.atomicfu.get()
val upstream = gradle.extensions.extraProperties.get("rachel.harmony.$name.sources") as File

extensions.configure<KotlinMultiplatformExtension> {
    explicitApi()
    compilerOptions {
        freeCompilerArgs.addAll("-Xexpect-actual-classes", "-Xdont-warn-on-error-suppression")
        optIn.addAll("kotlinx.atomicfu.locks.ExperimentalThreadBlockingApi", "kotlinx.cinterop.ExperimentalForeignApi")
    }

    sourceSets {
        val commonMain = getByName("commonMain") {
            kotlin.srcDir(upstream.resolve("src/commonMain/kotlin"))
        }
        val concurrentMain = create("concurrentMain") {
            dependsOn(commonMain)
            kotlin.srcDir(upstream.resolve("src/concurrentMain/kotlin"))
        }
        val nativeMain = create("nativeMain") {
            dependsOn(concurrentMain)
            kotlin.srcDir(upstream.resolve("src/nativeMain/kotlin"))
        }
        val nativeUnixLikeMain = create("nativeUnixLikeMain") {
            dependsOn(nativeMain)
            kotlin.srcDir(upstream.resolve("src/nativeUnixLikeMain/kotlin"))
        }
        getByName("harmonyMain") {
            dependsOn(nativeUnixLikeMain)
            kotlin.srcDir(upstream.resolve("src/harmonyMain/kotlin"))
        }
    }

    (targets.getByName("ohosArm64") as KotlinNativeTarget).compilations.getByName("main").cinterops.create("interop") {
        definitionFile.set(upstream.resolve("src/nativeInterop/cinterop/interop.def"))
    }
}
