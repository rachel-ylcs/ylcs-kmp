import love.yinlin.gradle.*
import love.yinlin.repository.C

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.kotlinSerialization,
        libs.plugins.composeMultiplatform,
        libs.plugins.composeCompiler,
        libs.plugins.androidLibrary,
    )
}

rachel {
    multiplatform {
        nativeDesktopTarget = true
        harmonyTarget = true

        sources {
            commonMain {
                lib(
                    libs.compose.resources,

                    projects.ylcsModule.compose.components.calendar,
                    ExportLib,
                    projects.ylcsApp.app.global,
                    projects.ylcsApp.app.account,
                    projects.ylcsApp.app.activity,
                    projects.ylcsApp.app.community,
                    projects.ylcsApp.app.game,
                    projects.ylcsApp.app.gameGuessLyrics,
                    projects.ylcsApp.app.gameRhyme,
                    projects.ylcsApp.app.information,
                    projects.ylcsApp.app.music,
                    projects.ylcsApp.app.photo,
                    projects.ylcsApp.app.radio,
                    projects.ylcsApp.app.viewer,
                    projects.ylcsApp.app.world,
                )
            }

            clientMain(commonMain)

            androidMain(clientMain)

            desktopMain(clientMain)

            iosMain(clientMain)

            harmonyMain(clientMain)

            windowsMain(clientMain)

            linuxMain(clientMain)

            macosMain(clientMain)

            webMain(commonMain)

            jsMain(webMain)

            wasmJsMain(webMain)
        }

        actions {
            tasks.register<WriteProperties>("appGenVersionConfig") {
                description = "生成应用版本号配置"
                destinationFile = layout.buildDirectory.file("app-version.properties")
                property("version", C.versionName)
            }
        }
    }
}
