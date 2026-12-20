import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.tasks.CInteropProcess
import java.util.Properties

val extras = gradle.extensions.extraProperties
val skiko = extras.get("rachel.harmony.skiko") as String
val vendor = extras.get("rachel.harmony.vendor") as File
val upstream = vendor.resolve("skiko-sources/$skiko/skiko")
val coreSources = upstream.resolve("src")
val ganeshSources = upstream.resolve("skiko-ganesh/src")
val platformSources = upstream.resolve("skiko-platform/src")
val directory = extras.get("rachel.harmony.directory") as File
val adaptation = directory.parentFile.resolve("ylcs-adaptation/org.jetbrains.skiko.skiko/src/harmonyMain")
val archive = directory.resolve("build/skia/$skiko/librachel_skiko.a")

version = skiko

extensions.configure<KotlinMultiplatformExtension> {
    val compilerProfile = Properties().apply { directory.parentFile.resolve("gradle.properties").inputStream().use(::load) }
    compilerOptions {
        freeCompilerArgs.addAll(compilerProfile.getProperty("rachel.kotlin.compilerArgs").split(','))
        optIn.addAll("kotlinx.cinterop.ExperimentalForeignApi", "kotlin.experimental.ExperimentalNativeApi",
            "kotlin.native.SymbolNameIsInternal", "org.jetbrains.skiko.InternalSkikoApi")
    }
    sourceSets.getByName("commonMain") {
        kotlin.srcDirs(coreSources.resolve("commonMain/kotlin"), ganeshSources.resolve("commonMain/kotlin"), platformSources.resolve("commonMain/kotlin"))
        dependencies { implementation(libs.kotlinx.coroutines) }
    }
    sourceSets.getByName("harmonyMain").kotlin.srcDirs(
        adaptation.resolve("kotlin"),
        coreSources.resolve("nativeMain/kotlin"),
        coreSources.resolve("nativeJsMain/kotlin"),
        ganeshSources.resolve("nativeMain/kotlin"),
        platformSources.resolve("nativeMain/kotlin")
    )
    (targets.getByName("ohosArm64") as KotlinNativeTarget).compilations.getByName("main").cinterops.create("skiko") {
        definitionFile.set(adaptation.resolve("cinterop/skiko.def"))
        extraOpts("-libraryPath", archive.parentFile.invariantSeparatorsPath)
    }
}
tasks.withType<CInteropProcess>().configureEach { inputs.file(archive) }
