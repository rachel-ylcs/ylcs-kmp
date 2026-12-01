if (!providers.gradleProperty("idea.sync.active").isPresent) {
    logger.lifecycle("Run the open-harmony prepareVerification task, then reload this Gradle build.")
}
