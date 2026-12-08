import love.yinlin.repository.C

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.composeMultiplatform,
        libs.plugins.composeCompiler,
    )
}

rachel {
    multiplatform {
        desktopTarget = false
        webTarget = false
        iosFrameworkBaseName = C.app.projectName
        iosFrameworkIsStatic = true

        sources {
            iosMain(commonMain) {
                lib(projects.ylcsApp.app.portal)
            }
        }

        actions {
            tasks.register<WriteProperties>("appleGenVersionConfig") {
                description = "生成苹果版本号配置"
                destinationFile = layout.projectDirectory.file("xcode/Configuration/Version.xcconfig")
                property("BUNDLE_VERSION", C.version)
                property("BUNDLE_SHORT_VERSION_STRING", C.versionName)
            }
        }
    }
}
