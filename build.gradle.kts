import love.yinlin.repository.tip.showtime
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.targets.js.yarn.YarnPlugin
import org.jetbrains.kotlin.gradle.targets.js.yarn.YarnRootExtension
import org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnPlugin
import org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnRootExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

plugins {
    idea
    install(
        libs.plugins.rachel,
        libs.plugins.nativeBridge,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.kotlinSerialization,
        libs.plugins.kotlinJvm,
        libs.plugins.composeMultiplatform,
        libs.plugins.composeCompiler,
        libs.plugins.androidApplication,
        libs.plugins.androidLibrary,
        libs.plugins.mavenPublish,
        libs.plugins.dokka,
        libs.plugins.kotlinxBenchmark,
        apply = false
    )
}

idea.module {
    excludeDirs.add(file("vendor"))
}

val yarnLockStore = layout.projectDirectory.dir("gradle/kotlin-js-store")
plugins.withType<YarnPlugin>().configureEach {
    extensions.configure<YarnRootExtension> {
        lockFileDirectoryProperty.set(yarnLockStore)
    }
}
plugins.withType<WasmYarnPlugin>().configureEach {
    extensions.configure<WasmYarnRootExtension> {
        lockFileDirectoryProperty.set(yarnLockStore.dir("wasm"))
    }
}

val kotlinLanguage = KotlinVersion.fromVersion(libs.versions.kotlin.get().split('.').take(2).joinToString("."))
allprojects {
    tasks.withType<KotlinCompilationTask<*>>().configureEach {
        compilerOptions.languageVersion.set(kotlinLanguage)
        compilerOptions.apiVersion.set(kotlinLanguage)
    }
}

showtime()
