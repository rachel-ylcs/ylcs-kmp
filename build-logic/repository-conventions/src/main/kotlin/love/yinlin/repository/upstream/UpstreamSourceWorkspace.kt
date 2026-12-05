package love.yinlin.repository.upstream

import love.yinlin.gradle.UpstreamSourceResolver
import love.yinlin.repository.nativecompose.NativeUpstreamSync
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import java.io.File

internal fun Project.registerUpstreamSources(repository: File, nativeWorkspace: File?) {
    extensions.add(UpstreamSourceResolver::class.java, "rachelUpstreamSources", UpstreamSourceResolver { name ->
        val source = providers.of(UpstreamSourceWorkspace::class.java) {
            parameters.repository.fileValue(repository)
            parameters.nativeWorkspace.fileValue(nativeWorkspace)
            parameters.name.set(name)
            parameters.offline.set(gradle.startParameter.isOffline)
        }
        layout.dir(source).get()
    })
}

internal abstract class UpstreamSourceWorkspace : ValueSource<File, UpstreamSourceWorkspace.Parameters> {
    interface Parameters : ValueSourceParameters {
        val repository: DirectoryProperty
        val nativeWorkspace: DirectoryProperty
        val name: Property<String>
        val offline: Property<Boolean>
    }

    // IDE models and build tasks use the same prepared sources, even when the bridge is off.
    override fun obtain(): File = when (val name = parameters.name.get()) {
        "sdl" -> parameters.nativeWorkspace.orNull?.asFile?.resolve("sdl/source")
            ?: NativeUpstreamSync(parameters.repository.get().dir("native-compose").asFile).prepareSdlSources(parameters.offline.get())
        else -> error("Unknown upstream source '$name'. Available source: sdl")
    }
}
