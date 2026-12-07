import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.tasks.CInteropProcess

val extras = gradle.extensions.extraProperties
val skiko = extras.get("rachel.harmony.skiko") as String
val vendor = extras.get("rachel.harmony.vendor") as File
val directory = extras.get("rachel.harmony.directory") as File
val upstream = vendor.resolve("skiko-sources/$skiko/skiko/skiko-skottie/src")
val adaptation = directory.parentFile.resolve("ylcs-adaptation/org.jetbrains.skiko.skiko-skottie/src/harmonyMain")
val archive = directory.resolve("build/skia/$skiko/librachel_skottie.a")

version = skiko

extensions.configure<KotlinMultiplatformExtension> {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
        optIn.addAll("kotlinx.cinterop.ExperimentalForeignApi", "kotlin.native.SymbolNameIsInternal", "org.jetbrains.skiko.InternalSkikoApi")
    }
    sourceSets.getByName("commonMain") {
        kotlin.srcDir(upstream.resolve("commonMain/kotlin"))
        dependencies { api(project(":skiko")) }
    }
    sourceSets.getByName("harmonyMain").kotlin.srcDirs(upstream.resolve("nativeMain/kotlin"), upstream.resolve("nativeJsMain/kotlin"))
    (targets.getByName("ohosArm64") as KotlinNativeTarget).compilations.getByName("main").cinterops.create("skottie") {
        definitionFile.set(adaptation.resolve("cinterop/skottie.def"))
        extraOpts("-libraryPath", archive.parentFile.invariantSeparatorsPath)
    }
}

tasks.withType<CInteropProcess>().configureEach { inputs.file(archive) }
