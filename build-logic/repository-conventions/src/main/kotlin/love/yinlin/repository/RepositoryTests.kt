package love.yinlin.repository

import org.gradle.api.Project
import org.gradle.api.tasks.testing.AbstractTestTask
import org.gradle.api.tasks.testing.TestDescriptor
import org.gradle.api.tasks.testing.TestListener
import org.gradle.api.tasks.testing.TestResult
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.gradle.kotlin.dsl.withType

val repositoryTestToolingModules = setOf(":ylcs-module:build-tool", ":ylcs-module:dokka", ":ylcs-module:lint")

internal fun Project.configureRepositoryTests() {
    if (!path.startsWith(":ylcs-module:") || path in repositoryTestToolingModules) return
    if (providers.environmentVariable("GITHUB_ACTIONS").orNull == "true") {
        extensions.extraProperties.set("rachel.repository.lightweightNativeTests", true)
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
