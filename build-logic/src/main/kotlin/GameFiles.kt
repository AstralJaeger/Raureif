import javax.inject.Inject
import org.gradle.api.Action
import org.gradle.api.Task
import org.gradle.api.file.Directory
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.Provider

/** Puts settings into the folder of the game right before it starts, so that it does not ask anything. */
abstract class GameFiles @Inject constructor(
    private val source: Directory,
    private val gameDirectory: Provider<Directory>,
    private val files: FileSystemOperations,
) : Action<Task> {
    override fun execute(task: Task) {
        files.copy {
            from(source)
            into(gameDirectory)
        }
    }
}
