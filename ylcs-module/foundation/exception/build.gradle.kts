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

            val windowsLinuxMain by create(commonMain)

            windowsMain(windowsLinuxMain)

            linuxMain(windowsLinuxMain)

            macosMain(appleMain)
        }
    }
}
