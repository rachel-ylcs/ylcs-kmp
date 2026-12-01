import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

version = libs.versions.kotlinxIo.get()
val upstream = gradle.extensions.extraProperties.get("rachel.harmony.$name.sources") as File

extensions.configure<KotlinMultiplatformExtension> {
    explicitApi()
    compilerOptions.freeCompilerArgs.addAll("-Xexpect-actual-classes", "-Xreturn-value-checker=full")
    sourceSets {
        val commonMain = getByName("commonMain") {
            kotlin.srcDir(upstream.resolve("common/src"))
            dependencies { api(libs.kotlinx.bytestring) }
        }
        val nativeMain = create("nativeMain") {
            dependsOn(commonMain)
            kotlin.srcDir(upstream.resolve("native/src"))
        }
        val nativeNonAppleMain = create("nativeNonAppleMain") {
            dependsOn(nativeMain)
            kotlin.srcDir(upstream.resolve("nativeNonApple/src"))
        }
        val nativeNonAndroidMain = create("nativeNonAndroidMain") {
            dependsOn(nativeMain)
            kotlin.srcDir(upstream.resolve("nativeNonAndroid/src"))
        }
        val nativeNonMingwMain = create("nativeNonMingwMain") {
            dependsOn(nativeMain)
            kotlin.srcDir(upstream.resolve("nativeNonMingw/src"))
        }
        val unixMain = create("unixMain") {
            dependsOn(nativeNonAppleMain)
            dependsOn(nativeNonMingwMain)
            kotlin.srcDir(upstream.resolve("unix/src"))
        }
        getByName("harmonyMain") {
            dependsOn(unixMain)
            dependsOn(nativeNonAndroidMain)
            kotlin.srcDir(upstream.resolve("harmony/src"))
        }
    }
}
