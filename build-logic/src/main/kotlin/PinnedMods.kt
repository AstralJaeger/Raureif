import javax.inject.Inject
import org.gradle.api.Action
import org.gradle.api.GradleException
import org.gradle.api.Task
import org.gradle.api.file.Directory
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.Provider

/** Puts mods and shader packs of others into the folder of a game, if they are exactly the files that somebody has looked at before. */
abstract class PinnedMods @Inject constructor(
    private val gameDirectory: Provider<Directory>,
    private val downloads: FileCollection,
    private val expected: List<PinnedMod>,
) : Action<Task> {
    override fun execute(task: Task) {
        val files = downloads.files.associateBy { it.name }
        expected.forEach { pinned ->
            val file = files[pinned.download]
                ?: throw GradleException("${pinned.file} was not downloaded as ${pinned.download}, but there are ${files.keys}")
            pinned.check(file)
            file.copyTo(gameDirectory.get().asFile.resolve(if (pinned.isShaderPack) "shaderpacks" else "mods").resolve(pinned.file))
        }
    }
}
