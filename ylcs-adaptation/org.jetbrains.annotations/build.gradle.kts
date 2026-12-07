import love.yinlin.adaptation.adaptation

adaptation {
    harmony()
    val version = libs.findLibrary("jetbrains-annotation").orElseThrow().get().versionConstraint.requiredVersion
    sourcesArtifact("org.jetbrains:annotations-linuxX64:$version:sources@jar")
    upstreamSources("harmonyMain", "nonJvmMain")
    optIn("kotlin.ExperimentalMultiplatform")
}
