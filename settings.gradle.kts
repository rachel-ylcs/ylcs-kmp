import love.yinlin.repository.openharmony.applyHarmonySdkProfile
import love.yinlin.repository.loadApplicationSettings

pluginManagement {
    includeBuild("build-logic")
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("ylcs.repository")
}

adaptations {
    directory("ylcs-adaptation")
}

repository {
    name = "ylcs-kmp"
    namespace = "love.yinlin"
    homepage = "https://github.com/rachel-ylcs/ylcs-kmp"
    organization = "银临茶舍"
    copyright = "© 2024-2026 银临茶舍 版权所有"

    rachel {
        stripFirstPathSegment = true

        languageFeatures = providers.gradleProperty("rachel.kotlin.compilerArgs").get().split(',')

        resourceExcludes = listOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "DebugProbesKt.bin"
        )

        composeReports = true

        jvm {
            version = 25
            androidVersion = 25
            args = listOf(
                "--enable-native-access=ALL-UNNAMED",
                "-XX:+UseCompactObjectHeaders"
            )
        }

        android {
            minSdk = 28
            compileSdk = 37 to 2
            targetSdk = 37
            ndkAbi = listOf("arm64-v8a")
            ndkVersion = "29.0.14206865"
        }

        harmony {
            namespace = "${this@repository.namespace}.rachel"
            settings.applyHarmonySdkProfile(this, settingsDir.resolve("open-harmony"))
            deviceTarget = "127.0.0.1:5555"
        }

        ios {
            frameworkByDefault = false
            target = "26.0"
            linkUIKit = true
        }

        desktop {
            proguardVersion = "7.10.0"
        }

        web {
            executableByDefault = false
            webServerPort = 8000
            jsTarget = "es2020"
        }

        native {
            val toolPaths = gradle.extensions.extraProperties
            if (toolPaths.has("rachel.native.cmakeExecutable")) cmakeExecutable = toolPaths.get("rachel.native.cmakeExecutable") as String
            if (toolPaths.has("rachel.native.ninjaExecutable")) ninjaExecutable = toolPaths.get("rachel.native.ninjaExecutable") as String
            buildType = "Release"
            parallelism = 8
        }

        publishing {
            central = true
            automaticRelease = false
            validateDeployment = false
            sign = true
            inceptionYear = "2025"
            licenseName = "MIT License"
            licenseUrl = "https://opensource.org/license/MIT"
        }
    }

    loadApplicationSettings(settingsDir.resolve("gradle/application.properties"))

    modules {
        module("ylcs-module") {
            /* -----------------  工具模块  ----------------- */

            module("build-tool", "benchmark", "dokka", "lint")

            /* -----------------  库模块  ----------------- */

            module("runtime", "core")

            module("foundation") {
                module("context")
                module("filesystem", "network", "startup", "os")
                module("picker", "kv", "exception")
                module("checksum", "digest", "compression", "cryptography", "archive")
                module("text") {
                    module("facade", "fts", "diff", "semver")
                }
                module("structure") {
                    module("priority-queue", "union-find", "ring-buffer", "lru-map", "multi-map", "bit-set", "bloom-filter", "dependency-graph")
                }
                module("parser") {
                    module("arguments", "lrc", "markdown", "toml", "yaml", "csv", "ini", "properties", "xml", "svg")
                }
            }

            module("compose") {
                module("core")
                module("platform-view", "shader")
                module("theme", "icons", "ui")
                module("cache", "config")
                module("screen", "app")
                module("image") {
                    module("core", "loader", "network", "standard", "svg", "ico", "animated-raster", "live-photo", "view")
                }
                module("game") {
                    module("core")
                }
                module("components") {
                    module(
                        "blur",
                        "calendar",
                        "data-table",
                        "drag-drop",
                        "hexview",
                        "log-output",
                        "lottie",
                        "media",
                        "pagination-layout",
                        "palette",
                        "picker",
                        "qrcode",
                        "reordering",
                        "rich-text",
                        "webview"
                    )
                }
            }

            module("cs") {
                module("core")
                module("client-engine")
                module("server-engine")
                module("redis-client", "mysql-client")
            }

            module("platform") {
                module("libloader")

                module("web") {
                    module("core")
                }

                module("ffi") {
                    module("core")
                    module("posix", "win32", "macos")
                }

                module("native") {
                    module("resources")
                    module("win32") {
                        module("core")
                    }
                    module("harmony") {
                        module("core", "napi", "arkts")
                    }
                }
            }
        }

        /* -----------------  应用模块  ----------------- */

        module("ylcs-app") {
            module("app") {
                module("global", "portal")
                module("viewer")
                module("information", "activity", "community", "account", "music", "photo", "radio", "world")
                module("game", "game-guess-lyrics", "game-rhyme")
            }

            module("cs", "mod", "third-party")
            module("gallery", "modern-screen")
            nativeCompose {
                module("mod-manager")
                module("native-desktop-app")
            }
            module("android-app", "desktop-app", "ios-app")
            harmony {
                module("harmony-app")
            }
            module("web-app", "server")
        }
    }
}
