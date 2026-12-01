import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

version = libs.versions.kotlinxIo.get()
val upstream = gradle.extensions.extraProperties.get("rachel.harmony.$name.sources") as File

extensions.configure<KotlinMultiplatformExtension> {
    explicitApi()
    compilerOptions.freeCompilerArgs.addAll("-Xexpect-actual-classes", "-Xreturn-value-checker=full")
    sourceSets {
        val commonMain = getByName("commonMain") {
            kotlin.srcDir(upstream.resolve("common/src"))
        }
        val nativeMain = create("nativeMain") {
            dependsOn(commonMain)
            kotlin.srcDir(upstream.resolve("native/src"))
        }
        getByName("harmonyMain").dependsOn(nativeMain)
    }
}
