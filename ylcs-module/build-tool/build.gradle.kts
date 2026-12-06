import org.gradle.api.tasks.testing.AbstractTestTask
import org.gradle.api.tasks.testing.TestDescriptor
import org.gradle.api.tasks.testing.TestListener
import org.gradle.api.tasks.testing.TestResult
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.TestExecutable

afterEvaluate {
    val toolingModules = setOf(project, project(":ylcs-module:dokka"), project(":ylcs-module:lint"))
    val modules = project(":ylcs-module").subprojects.filterNot { it in toolingModules }

    modules.forEach { module ->
        if (providers.environmentVariable("GITHUB_ACTIONS").orNull == "true") {
            module.plugins.withId("org.jetbrains.kotlin.multiplatform") {
                module.extensions.getByType<KotlinMultiplatformExtension>().targets.withType<KotlinNativeTarget>().configureEach {
                    if (konanTarget.name in setOf("mingw_x64", "linux_x64", "macos_arm64", "macos_x64")) {
                        binaries.withType<TestExecutable>().configureEach {
                            // CI runs tests without the cost of DWARF generation or Release optimization.
                            debuggable = false
                            optimized = false
                            // KGP normally enables assertions with debuggable; retain them explicitly.
                            freeCompilerArgs += "-enable-assertions"
                        }
                    }
                }
            }
        }
        module.tasks.withType<AbstractTestTask>().configureEach {
            val testPath = path
            val testLogger = logger
            testLogging {
                events(TestLogEvent.FAILED, TestLogEvent.SKIPPED)
                exceptionFormat = TestExceptionFormat.FULL
                showExceptions = true
                showCauses = true
                showStackTraces = true
                stackTraceFilters.clear()
            }
            addTestListener(object : TestListener {
                override fun beforeSuite(suite: TestDescriptor) { }
                override fun beforeTest(testDescriptor: TestDescriptor) { }
                override fun afterTest(testDescriptor: TestDescriptor, result: TestResult) { }
                override fun afterSuite(suite: TestDescriptor, result: TestResult) {
                    if (suite.parent == null) {
                        testLogger.lifecycle(
                            "TEST SUMMARY | $testPath | total=${result.testCount} " +
                            "passed=${result.successfulTestCount} failed=${result.failedTestCount} " +
                            "skipped=${result.skippedTestCount}"
                        )
                    }
                }
            })
        }
    }

    tasks.register("androidTest") {
        group = "verification"
        description = "运行所有库模块的Android单元测试"
        dependsOn(modules.map { module -> module.tasks.matching { it.name == "testAndroidHostTest" } })
    }

    tasks.register("iosTest") {
        group = "verification"
        description = "运行所有库模块的iOS ARM64模拟器单元测试"
        dependsOn(modules.map { module -> module.tasks.matching { it.name == "iosSimulatorArm64Test" } })
    }

    tasks.register("desktopTest") {
        group = "verification"
        description = "运行所有库模块的Desktop及JVM单元测试"
        dependsOn(modules.map { module ->
            module.tasks.matching {
                it.name == "desktopTest" || (it.name == "test" && module.plugins.hasPlugin("org.jetbrains.kotlin.jvm"))
            }
        })
    }

    tasks.register("harmonyHostTest") {
        group = "verification"
        description = "在宿主 JVM 上运行已启用鸿蒙的模块测试"
        dependsOn(modules.map { module -> module.tasks.matching { it.name == "harmonyHostTest" } })
    }

    tasks.register("jsTest") {
        group = "verification"
        description = "运行所有库模块的Web JS单元测试"
        dependsOn(modules.map { module -> module.tasks.matching { it.name == "jsTest" } })
    }

    tasks.register("wasmJsTest") {
        group = "verification"
        description = "运行所有库模块的Web Wasm单元测试"
        dependsOn(modules.map { module -> module.tasks.matching { it.name == "wasmJsTest" } })
    }

    tasks.register("windowsTest") {
        group = "verification"
        description = "运行所有库模块的Windows Native单元测试"
        dependsOn(modules.map { module -> module.tasks.matching { it.name == "windowsTest" } })
    }

    tasks.register("linuxTest") {
        group = "verification"
        description = "运行所有库模块的Linux Native单元测试"
        dependsOn(modules.map { module -> module.tasks.matching { it.name == "linuxTest" } })
    }

    tasks.register("macosTest") {
        group = "verification"
        description = "运行所有库模块的macOS Native单元测试"
        dependsOn(modules.map { module -> module.tasks.matching { it.name == "macosTest" } })
    }
}
