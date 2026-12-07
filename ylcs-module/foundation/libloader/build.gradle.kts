plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.androidLibrary,
        libs.plugins.mavenPublish,
        libs.plugins.dokka,
    )
}

rachel {
    multiplatform {
        nativeDesktopTarget = true
        harmonyTarget = true

        interop {
            harmony {
                cpp("dlfcn")
            }
        }

        sources {
            posixMain(commonMain)

            jvmMain(commonMain)

            androidMain(jvmMain)

            iosMain(posixMain)

            desktopMain(jvmMain)

            webMain(commonMain)

            jsMain(webMain)

            wasmJsMain(webMain)

            windowsMain(commonMain)

            linuxMain(posixMain)

            macosMain(posixMain)
        }
    }
}
