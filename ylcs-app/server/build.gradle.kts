import love.yinlin.gradle.BuildPlatform
import love.yinlin.repository.C

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.kotlinSerialization,
    )
}

rachel {
    nativeExecutable {
        nativeDesktopTarget = true

        resources {
            compress = true
        }

        sources {
            nativeDesktopMain(commonMain) {
                lib(
                    projects.ylcsApp.cs,

                    projects.ylcsModule.platform.native.resources,

                    projects.ylcsModule.foundation.cryptography,
                    projects.ylcsModule.foundation.digest,

                    projects.ylcsModule.cs.serverEngine,
                    projects.ylcsModule.cs.serverServiceMysql,
                    projects.ylcsModule.cs.serverServiceRedis,
                )
            }
        }

        artifacts {
            val binary = releaseExecutable(BuildPlatform.Linux)
            copy("serverPublish", binary, C.root.outputs, description = "发布服务端")
        }

        runs {
            nativeExecutable {
                debug("serverRunDebug", "运行Debug服务端")
                release("serverRunRelease", "运行Release服务端")
                arguments = listOf("--cd=${C.root.work.server.asFile}")
            }
        }
    }
}
