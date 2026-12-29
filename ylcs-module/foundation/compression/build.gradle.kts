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
                    ExportLib,
                    projects.ylcsModule.core,
                    projects.ylcsModule.foundation.checksum,
                    projects.ylcsModule.foundation.digest,
                )
            }

            commonTest {
                lib(
                    libs.test,
                    libs.kotlinx.coroutines.test,
                )
            }

            nativeMain(commonMain) {
                kotlin.srcDir("src/zlibMain/kotlin")
            }
            appleMain(nativeMain)
            jvmMain(commonMain)
            webMain(commonMain)
            androidMain(jvmMain)
            desktopMain(jvmMain)
            iosMain(appleMain)
            windowsMain(nativeMain)
            linuxMain(nativeMain)
            macosMain(appleMain)
            jsMain(webMain)
            wasmJsMain(webMain)
            harmonyMain(commonMain) {
                kotlin.srcDir("src/zlibMain/kotlin")
            }
        }
    }
}
