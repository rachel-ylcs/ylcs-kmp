import love.yinlin.gradle.ExportLib

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.mavenPublish,
        libs.plugins.dokka,
    )
}

rachel {
    multiplatform {
        iosTarget = false
        desktopTarget = false

        sources {
            webMain(commonMain) {
                lib(
                    libs.kotlinx.coroutines,
                    ExportLib,
                    projects.ylcsModule.runtime,
                    libs.kotlinx.browser,
                )
            }

            jsMain(webMain)

            wasmJsMain(webMain)

            webTest(commonTest) {
                lib(
                    libs.test,
                    libs.kotlinx.coroutines.test
                )
            }

            jsTest(webTest)

            wasmJsTest(webTest)
        }
    }
}
