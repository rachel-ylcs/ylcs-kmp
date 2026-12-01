package love.yinlin.repository

import love.yinlin.repository.nativecompose.NativeUpstreamSync
import org.gradle.api.DefaultTask
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

@DisableCachingByDefault(because = "SDL sources are verified in the shared Native source cache")
abstract class PreparePickerSdlTask : DefaultTask() {
    @get:Internal
    abstract val nativeDirectory: DirectoryProperty

    @get:Internal
    abstract val offline: Property<Boolean>

    @get:Internal
    val sourceDirectory: Provider<Directory> get() = nativeDirectory.map { directory ->
        val root = directory.asFile
        directory.dir(NativeUpstreamSync(root).sdlSourceDirectory().relativeTo(root).invariantSeparatorsPath)
    }

    init {
        group = "native setup"
        description = "Prepare the shared SDL sources for the JVM desktop file picker"
        offline.convention(project.gradle.startParameter.isOffline)
    }

    @TaskAction
    fun prepare() {
        val source = NativeUpstreamSync(nativeDirectory.get().asFile).preparePickerSdl(offline.get())
        check(source == sourceDirectory.get().asFile.canonicalFile) { "SDL source selection changed during preparation" }
    }
}
