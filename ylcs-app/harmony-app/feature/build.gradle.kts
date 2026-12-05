import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

plugins {
    id("love.yinlin.rachel")
}

repositories {
    (gradle.extensions.extraProperties.get("rachel.harmony.mirror") as? String)?.let { maven("$it/central") }
    mavenCentral()
}

rachel {
    multiplatform {
        iosTarget = false
        desktopTarget = false
        webTarget = false
        harmonyTarget = true

        kotlin { jvm() }

        sources {
            commonMain {
                lib(love.yinlin.gradle.ExportLib, libs.kotlinx.coroutines)
            }

            harmonyMain {
                lib(project(":ylcs-module:core"))
            }
        }
    }
}

val coroutines = libs.kotlinx.coroutines.asProvider().get()
val upstream = "${coroutines.module.group}:${coroutines.module.name}"
val upstreamVersion = coroutines.versionConstraint.requiredVersion
val kotlin = extensions.getByType<KotlinMultiplatformExtension>()
val harmonyEnabled = gradle.extensions.extraProperties.get("rachel.harmony.enabled") as Boolean
val harmonySourceSet = kotlin.sourceSets.findByName("harmonyMain") != null
val graphs = kotlin.targets.filter { it.name in setOf("ohosArm64", "jvm") }.associate { target ->
    val configuration = target.compilations.getByName("main").compileDependencyConfigurationName
    target.name to configurations.named(configuration).flatMap { it.incoming.resolutionResult.rootComponent }
}

tasks.register("verifyHarmonyDependencyRouting") {
    group = "verification"
    notCompatibleWithConfigurationCache("Inspects the example's KMP resolution graphs")
    doLast {
        check(("ohosArm64" in graphs) == harmonyEnabled && harmonySourceSet == harmonyEnabled) {
            "The OpenHarmony target and harmonyMain must follow local.properties"
        }
        val selected = graphs.mapValues { (_, graph) ->
            val dependency = graph.get().dependencies.firstOrNull {
                val requested = it.requested as? ModuleComponentSelector
                requested != null && "${requested.group}:${requested.module}" == upstream
            }
            checkNotNull(dependency as? ResolvedDependencyResult) { "Cannot resolve $upstream: $dependency" }.selected.id
        }
        val jvm = selected.getValue("jvm")
        check(jvm is ModuleComponentIdentifier && jvm.group == coroutines.module.group &&
            jvm.module in setOf(coroutines.module.name, "${coroutines.module.name}-jvm") && jvm.version == upstreamVersion) {
            "JVM did not select upstream $upstream:$upstreamVersion: $jvm"
        }
        if (harmonyEnabled) {
            val harmony = selected.getValue("ohosArm64")
            check(harmony is ProjectComponentIdentifier && harmony.projectPath == ":kotlinx-coroutines-core") {
                "OpenHarmony did not select the local port: $harmony"
            }
            logger.lifecycle("Verified $upstream routing: ohosArm64 → ${harmony.displayName}; JVM → ${jvm.displayName}")
        }
        else {
            logger.lifecycle("Verified OpenHarmony opt-out and upstream JVM dependency: ${jvm.displayName}")
        }
    }
}
