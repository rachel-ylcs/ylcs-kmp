import love.yinlin.gradle.ExportLib

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.kotlinSerialization,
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
                    projects.ylcsModule.foundation.checksum,
                    projects.ylcsModule.foundation.digest,
                    ExportLib,
                    projects.ylcsModule.core
                )
            }

            commonTest {
                lib(
                    libs.test,
                    libs.kotlinx.coroutines.test,
                )
            }

            cinteropMain(commonMain)

            appleMain(cinteropMain)

            jvmMain(commonMain)

            androidMain(jvmMain)

            iosMain(appleMain)

            harmonyMain(commonMain)

            desktopMain(jvmMain)

            webMain(commonMain)

            jsMain(webMain)

            wasmJsMain(webMain)

            windowsMain(cinteropMain)

            linuxMain(cinteropMain)

            macosMain(appleMain)
        }
    }
}
