import love.yinlin.gradle.ExportLib

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.kotlinSerialization,
        libs.plugins.mavenPublish,
        libs.plugins.dokka,
    )
}

rachel {
    multiplatform {
        iosTarget = false
        desktopTarget = false
        webTarget = false
        harmonyTarget = true

        sources {
            harmonyMain(commonMain) {
                lib(
                    ExportLib,
                    projects.ylcsModule.core,
                    projects.ylcsModule.platform.native.harmony.napi,
                    projects.ylcsModule.platform.native.harmony.core,
                )
            }
        }
    }
}
