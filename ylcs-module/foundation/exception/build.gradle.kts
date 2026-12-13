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

            appleMain(commonMain)

            jvmMain(commonMain)

            androidMain(jvmMain)

            iosMain(appleMain)

            desktopMain(jvmMain)

            webMain(commonMain)

            jsMain(webMain)

            wasmJsMain(webMain)

            windowsMain(commonMain)

            linuxMain(commonMain)

            harmonyMain(commonMain) {
                lib(projects.ylcsModule.platform.native.harmony.core)
            }

            macosMain(appleMain)
        }
    }
}
