package love.yinlin.gradle

import org.gradle.api.NamedDomainObjectContainer
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.gradle.api.Project
import org.gradle.api.plugins.JavaApplication
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.JavaExec
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.findByType
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.provideDelegate
import org.gradle.kotlin.dsl.register
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet

class KotlinJvmSourceSetsScope(
    p: Project,
    set: NamedDomainObjectContainer<KotlinSourceSet>
) : KotlinSourceSetsScope(p, set) {
    val main: KotlinSourceSet by lazy { set.named("main").get() }
    val test: KotlinSourceSet by lazy { set.named("test").get() }
}

open class KotlinJvmTemplate : KotlinTemplate<KotlinJvmExtension>() {
    internal val interopSettings = KotlinJvmInterop()
    fun interop(block: KotlinJvmInterop.() -> Unit) { interopSettings.block() }

    private var sourceBlock: KotlinJvmSourceSetsScope.() -> Unit = {}
    fun sources(block: KotlinJvmSourceSetsScope.() -> Unit) {
        val previous = sourceBlock
        sourceBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinJvmSourceSetsScope.source() { sourceBlock(this) }

    fun javaExec(name: String, mainClass: String, block: JavaExec.() -> Unit = {}) = owner.tasks.register<JavaExec>(name) {
        val main = owner.extensions.getByType<JavaPluginExtension>().sourceSets.named("main")
        classpath(main.map { it.runtimeClasspath })
        this.mainClass.set(mainClass)
        block()
    }

    private var desktopBlock: KotlinJvmExtension.() -> Unit = {}
    fun desktop(block: KotlinJvmExtension.() -> Unit) {
        val previous = desktopBlock
        desktopBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinJvmExtension.desktop() { desktopBlock(this) }

    var jvmName: String = ""
    var jvmMainClass: String? = null
    var jvmArgs: List<String> = emptyList()
    private var applicationBlock: JavaApplication.() -> Unit = {}
    fun application(block: JavaApplication.() -> Unit) {
        val previous = applicationBlock
        applicationBlock = {
            previous()
            block()
        }
    }
    internal fun JavaApplication.application() { applicationBlock(this) }

    final override fun Project.build(extension: KotlinJvmExtension) {
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = buildDefaults.jvm.compatibility
            targetCompatibility = buildDefaults.jvm.compatibility
        }

        with(extension) {
            compilerOptions {
                useLanguageFeature()
                jvmTarget.set(JvmTarget.fromTarget(buildDefaults.jvm.target))
            }

            desktop()

            KotlinJvmSourceSetsScope(this@build, sourceSets).source()

            action()
        }

        extensions.findByType<JavaApplication>()?.apply {
            mainClass.set(jvmMainClass)
            applicationName = jvmName.ifEmpty { uniqueSafeName }
            applicationDefaultJvmArgs = buildList {
                addAll(jvmArgs)
                addAll(buildDefaults.jvm.args)
            }
            application()
        }

        configureActions()
        registerDesktopProguard(extension.target.compilations.getByName("main"))
        registerDesktopNative(desktopNativeJVMSourceDir, "jar", interopSettings.desktopSettings.sources.toList())
    }
}
