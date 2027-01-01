package love.yinlin.gradle

import org.gradle.api.Project
import org.gradle.kotlin.dsl.findByType
import org.jetbrains.compose.ComposeExtension
import org.jetbrains.compose.resources.ResourcesExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

open class KotlinNativeTemplate : KotlinTemplate<KotlinMultiplatformExtension>() {
    private val resourceOptions = NativeResourcesOptions()
    fun resources(block: NativeResourcesOptions.() -> Unit) { resourceOptions.block() }

    internal val interopSettings = KotlinNativeInterop()
    fun interop(block: KotlinNativeInterop.() -> Unit) { interopSettings.block() }

    // SourceSets
    private var sourceBlock: KotlinMultiplatformSourceSetsScope.() -> Unit = {}
    fun sources(block: KotlinMultiplatformSourceSetsScope.() -> Unit) {
        val previous = sourceBlock
        sourceBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinMultiplatformSourceSetsScope.source() { sourceBlock(this) }

    var nativeDesktopTarget: Boolean = false
    private var windowsTargetOverride: Boolean? = null
    private var linuxTargetOverride: Boolean? = null
    private var macosTargetOverride: Boolean? = null
    var windowsTarget: Boolean
        get() = windowsTargetOverride ?: nativeDesktopTarget
        set(value) { windowsTargetOverride = value }
    var linuxTarget: Boolean
        get() = linuxTargetOverride ?: nativeDesktopTarget
        set(value) { linuxTargetOverride = value }
    var macosTarget: Boolean
        get() = macosTargetOverride ?: nativeDesktopTarget
        set(value) { macosTargetOverride = value }
    private var windowsBlock: KotlinNativeTarget.() -> Unit = {}
    fun windows(block: KotlinNativeTarget.() -> Unit) {
        val previous = windowsBlock
        windowsBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinNativeTarget.windows() { windowsBlock(this) }
    private var linuxBlock: KotlinNativeTarget.() -> Unit = {}
    fun linux(block: KotlinNativeTarget.() -> Unit) {
        val previous = linuxBlock
        linuxBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinNativeTarget.linux() { linuxBlock(this) }
    private var macosBlock: KotlinNativeTarget.() -> Unit = {}
    fun macos(block: KotlinNativeTarget.() -> Unit) {
        val previous = macosBlock
        macosBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinNativeTarget.macos() { macosBlock(this) }
    private var nativeBlock: KotlinNativeTarget.() -> Unit = {}
    fun native(block: KotlinNativeTarget.() -> Unit) {
        val previous = nativeBlock
        nativeBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinNativeTarget.native() { nativeBlock(this) }

    open fun KotlinNativeTarget.baseNative() { native() }

    final override fun Project.build(extension: KotlinMultiplatformExtension) {
        with(extension) {
            compilerOptions {
                useLanguageFeature()
            }

            buildList {
                if (windowsTarget) add(mingwX64("windows") { windows() })
                if (linuxTarget) add(linuxX64("linux") { linux() })
                if (macosTarget) add(macosArm64("macos") { macos() })
            }.forEach { it.baseNative() }

            val scope = KotlinMultiplatformSourceSetsScope(this@build, extension).apply { source() }
            action()
            scope.configure()
        }

        if (hasKMPResources) {
            extensions.findByType<ComposeExtension>()?.extensions?.findByType<ResourcesExtension>()?.apply {
                publicResClass = true
                packageOfResClass = "$uniqueSafeModuleName.resources"
            }
        }

        registerNativeResources(extension, resourceOptions)
        configureActions()
        extension.targets.withType(KotlinNativeTarget::class.java).configureEach {
            configureSourceSetCInterops(this)
        }
        interopSettings.configureNative(extension)
        registerNativeCpp(extension, interopSettings.nativeSettings::resolveSources)
    }
}
