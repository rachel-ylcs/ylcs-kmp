plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-gradle-plugin`
}

group = "love.yinlin"
version = libs.versions.rachel.get()

dependencies {
    implementation(kotlin("stdlib"))
    implementation(localGroovy())
    implementation(project(path = ":public-plugin", configuration = "bootstrapElements"))
    implementation(project(path = ":native-bridge", configuration = "settingsElements"))
    compileOnly(libs.gradle.plugin.dokka)
    compileOnly(libs.gradle.plugin.kotlin.api)
    compileOnly(libs.gradle.plugin.kotlin.compiler.embeddable)
    compileOnly(libs.gradle.plugin.kotlin) { isTransitive = false }
}

val nativeSourcesDirectory = rootProject.layout.projectDirectory.dir("../native-compose")
tasks.register<JavaExec>("writeNativeCiInputs") {
    group = "native setup"
    description = "Resolve the Native cache identity and relevant catalog changes without preparing upstream sources"
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("love.yinlin.repository.nativecompose.NativeCiInputs")
    args(rootProject.projectDir.parentFile.absolutePath, layout.buildDirectory.file("native-ci/inputs.properties").get().asFile.absolutePath, providers.gradleProperty("native.ci.baseCatalog").getOrElse(""))
}

tasks.register<JavaExec>("prepareNativeSources") {
    group = "native setup"
    description = "Resolve the version catalog and prepare isolated Native Compose sources"
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("love.yinlin.repository.nativecompose.NativeSourcesMain")
    args(nativeSourcesDirectory.asFile.absolutePath)
    if (gradle.startParameter.isOffline) args("offline")
}

for ((taskName, command) in mapOf("checkNativeSources" to "sources", "verifyNativeHost" to "host", "assembleNativeRepository" to "assemble")) {
    tasks.register<JavaExec>(taskName) {
        group = "verification"
        description = "Verify Native Compose $command using maintained Kotlin checks"
        classpath = sourceSets.main.get().runtimeClasspath
        mainClass.set("love.yinlin.repository.nativecompose.verification.NativeVerification")
        args(command, nativeSourcesDirectory.asFile.absolutePath)
        if (command != "sources") dependsOn("prepareNativeSources")
    }
}

apply(from = "gradle/native-compose/publications.gradle.kts")

kotlin {
    jvmToolchain(25)
}

tasks.jar {
    manifest.attributes["Premain-Class"] = "love.yinlin.repository.CommonizerWarningFilter"
}

val versionResources = layout.buildDirectory.dir("generated/versionResources")
val repositoryVersions = tasks.register<WriteProperties>("repositoryVersions") {
    description = "生成仓库版本号信息"
    destinationFile = versionResources.map { it.file("rachel-repository-versions.properties") }
    property("current", libs.versions.rachel)
    property("code", libs.versions.rachelCode)
    property("minimum", libs.versions.rachelMinimum)
    property("minimumCode", libs.versions.rachelMinimumCode)
}

sourceSets.main {
    resources.srcDir(repositoryVersions.map { it.destinationFile.get().asFile.parentFile })
}

gradlePlugin {
    isAutomatedPublishing = false
    plugins {
        create("repository") {
            id = libs.plugins.repository.get().pluginId
            implementationClass = "love.yinlin.repository.RepositoryPlugin"
            displayName = "Rachel repository conventions"
            description = "Local shared Rachel and YLCS build configuration"
        }
        create("openHarmony") {
            id = "ylcs.open-harmony"
            implementationClass = "love.yinlin.repository.openharmony.OpenHarmonyPlugin"
            displayName = "Rachel OpenHarmony"
            description = "OpenHarmony SDK and Kotlin/Native toolchain tasks"
        }
        create("openHarmonySettings") {
            id = "ylcs.open-harmony.settings"
            implementationClass = "love.yinlin.repository.openharmony.OpenHarmonySettingsPlugin"
        }
        create("harmonyBridge") {
            id = "love.yinlin.harmony-bridge"
            implementationClass = "love.yinlin.repository.openharmony.HarmonyBridgePlugin"
            displayName = "Rachel OpenHarmony KMP bridge"
        }
        create("harmonyApplication") {
            id = "love.yinlin.harmony-application"
            implementationClass = "love.yinlin.repository.openharmony.HarmonyApplicationPlugin"
            displayName = "Rachel OpenHarmony application packaging"
        }
        create("nativeDokka") {
            id = "love.yinlin.native-dokka"
            implementationClass = "love.yinlin.repository.nativecompose.dokka.NativeDokkaPlugin"
        }
        create("nativeVendorDiagnostics") {
            id = "love.yinlin.native-vendor-diagnostics"
            implementationClass = "love.yinlin.repository.nativecompose.diagnostics.NativeVendorDiagnosticsPlugin"
        }
    }
}
