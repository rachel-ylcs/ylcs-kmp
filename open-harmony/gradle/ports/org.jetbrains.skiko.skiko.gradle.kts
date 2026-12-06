import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.tasks.CInteropProcess

val extras = gradle.extensions.extraProperties
val skiko = extras.get("rachel.harmony.skiko") as String
val vendor = extras.get("rachel.harmony.vendor") as File
val upstream = vendor.resolve("skiko-sources/$skiko/skiko/src")
val directory = extras.get("rachel.harmony.directory") as File
val archive = directory.resolve("build/skia/$skiko/librachel_skiko.a")

version = skiko

extensions.configure<KotlinMultiplatformExtension> {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
        optIn.addAll("kotlinx.cinterop.ExperimentalForeignApi", "kotlin.experimental.ExperimentalNativeApi",
            "kotlin.native.SymbolNameIsInternal", "org.jetbrains.skiko.InternalSkikoApi")
    }
    sourceSets.getByName("commonMain") {
        kotlin.srcDir(upstream.resolve("commonMain/kotlin"))
        dependencies { implementation(libs.kotlinx.coroutines) }
    }
    sourceSets.getByName("harmonyMain").kotlin.srcDirs(
        upstream.resolve("nativeMain/kotlin"),
        upstream.resolve("nativeJsMain/kotlin")
    )
    (targets.getByName("ohosArm64") as KotlinNativeTarget).compilations.getByName("main").cinterops.create("skiko") {
        definitionFile.set(layout.projectDirectory.file("src/harmonyMain/cinterop/skiko.def"))
        extraOpts("-libraryPath", archive.parentFile.invariantSeparatorsPath)
    }
}
tasks.withType<CInteropProcess>().configureEach { inputs.file(archive) }
