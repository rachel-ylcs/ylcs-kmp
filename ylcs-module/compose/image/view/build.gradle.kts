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

rachel {
    multiplatform {
        nativeDesktopTarget = true
        harmonyTarget = true

        sources {
            commonMain {
                lib(
                    projects.ylcsModule.compose.image.network,
                    ExportLib,
                    projects.ylcsModule.compose.image.loader,
                    projects.ylcsModule.compose.image.core,
                    libs.compose.resources,
                    projects.ylcsModule.foundation.network,
                    projects.ylcsModule.compose.ui,
                )
            }

            commonTest {
                lib(
                    libs.test,
                    libs.kotlinx.coroutines.test,
                    projects.ylcsModule.compose.image.ico,
                    projects.ylcsModule.compose.image.livePhoto,
                    projects.ylcsModule.compose.image.svg,
                )
            }

            skikoMain(commonMain)

            androidMain(commonMain)

            iosMain(skikoMain)

            harmonyMain(skikoMain)

            desktopMain(skikoMain)

            webMain(skikoMain)

            jsMain(webMain)

            wasmJsMain(webMain)

            windowsMain(skikoMain)

            linuxMain(skikoMain)

            macosMain(skikoMain)
        }
    }
}
