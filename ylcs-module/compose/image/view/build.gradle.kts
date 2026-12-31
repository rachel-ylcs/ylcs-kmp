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
            commonTest {
                lib(libs.test, libs.kotlinx.coroutines.test)
            }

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

            jvmMain(commonMain)

            androidMain(jvmMain)

            skikoMain(commonMain)

            iosMain(skikoMain)

            harmonyMain(skikoMain)

            val pcMain by create(skikoMain)
            desktopMain(pcMain, jvmMain)
            desktopTest {
                lib(
                    projects.ylcsModule.compose.image.livePhoto,
                    projects.ylcsModule.compose.image.ico,
                    projects.ylcsModule.compose.image.animatedRaster,
                    projects.ylcsModule.compose.image.svg,
                )
            }

            nativeDesktopMain(pcMain)

            webMain(skikoMain)

            jsMain(webMain)

            wasmJsMain(webMain)
        }
    }
}
