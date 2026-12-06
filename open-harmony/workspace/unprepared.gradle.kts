if (!providers.gradleProperty("idea.sync.active").isPresent) {
    logger.lifecycle("Run the open-harmony syncUpstream task, then reload the OpenHarmony workspace.")
}
