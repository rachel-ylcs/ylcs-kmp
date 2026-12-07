package love.yinlin.repository

import org.gradle.api.Project
import org.gradle.api.tasks.testing.AbstractTestTask
import org.gradle.api.tasks.testing.TestDescriptor
import org.gradle.api.tasks.testing.TestListener
import org.gradle.api.tasks.testing.TestResult
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.TestExecutable

val repositoryTestToolingModules = setOf(":ylcs-module:build-tool", ":ylcs-module:dokka", ":ylcs-module:lint")

internal fun Project.configureRepositoryTests() {
    if (!path.startsWith(":ylcs-module:") || path in repositoryTestToolingModules) return
    if (providers.environmentVariable("GITHUB_ACTIONS").orNull == "true") {
        pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
            extensions.getByType<KotlinMultiplatformExtension>().targets.withType<KotlinNativeTarget>().configureEach {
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
    tasks.withType<AbstractTestTask>().configureEach {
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
