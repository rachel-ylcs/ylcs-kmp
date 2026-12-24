import love.yinlin.gradle.ExportLib

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.kotlinSerialization,
        libs.plugins.composeMultiplatform,
        libs.plugins.composeCompiler,
        libs.plugins.androidLibrary,
        libs.plugins.mavenPublish,
        libs.plugins.dokka,
    )
}

val desktopNativeResources = rootProject.layout.projectDirectory.dir("artifacts/desktopNative").asFile.absolutePath
tasks.withType<Test>().configureEach {
    if (name == "desktopTest") systemProperty("compose.application.resources.dir", desktopNativeResources)
}

rachel {
    multiplatform {
        nativeDesktopTarget = true
        harmonyTarget = true

        sources {
            commonTest {
                lib(libs.test, libs.kotlinx.coroutines.test)
            }

            commonMain {
                lib(
                    projects.ylcsModule.compose.cache,
                    ExportLib,
                    libs.compose.resources,
                    projects.ylcsModule.foundation.archive,
                    projects.ylcsModule.foundation.network,
                    projects.ylcsModule.compose.ui,
                )
            }

            jvmMain(commonMain)

            androidMain(jvmMain)

            skikoMain(commonMain)

            iosMain(skikoMain)

            harmonyMain(skikoMain) { lib(projects.ylcsModule.compose.components.media) }

            val pcMain by create(skikoMain) { lib(projects.ylcsModule.compose.components.media) }
            desktopMain(pcMain, jvmMain)

            nativeDesktopMain(pcMain)

            webMain(skikoMain)

            jsMain(webMain)

            wasmJsMain(webMain)
        }
    }
}
