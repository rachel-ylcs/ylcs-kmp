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
                )
            }

            commonTest {
                lib(
                    libs.test,
                    libs.kotlinx.coroutines.test,
                )
            }

            appleMain(commonMain)

            jvmMain(commonMain)

            androidMain(jvmMain)

            iosMain(appleMain)

            harmonyMain(commonMain) {
                lib(projects.ylcsModule.platform.native.harmony.core)
            }

            desktopMain(jvmMain)

            webMain(commonMain)

            jsMain(webMain)

            wasmJsMain(webMain)

            windowsMain(commonMain)

            linuxMain(commonMain)

            macosMain(appleMain)
        }
    }
}
