import java.nio.file.Files
import javax.inject.Inject
import org.gradle.api.Action
import org.gradle.api.GradleException
import org.gradle.api.Task
import org.gradle.api.file.Directory
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.Provider

/**
 * Deletes the world, settings and logs of the last run right before the game starts, so they stay for a look until then.
 * Refuses any directory that is not below the build directory, also behind a symbolic link.
 */
abstract class FreshGameDirectory @Inject constructor(
    private val gameDirectory: Provider<Directory>,
    private val buildDirectory: Provider<Directory>,
    private val files: FileSystemOperations,
) : Action<Task> {
    override fun execute(task: Task) {
        val directory = gameDirectory.get().asFile.toPath()
        if (!Files.exists(directory)) return
        val real = directory.toRealPath()
        val build = buildDirectory.get().asFile.toPath().toRealPath()
        if (real == build || !real.startsWith(build)) {
            throw GradleException("${task.path} does not delete $real, because it is not below $build")
        }
        files.delete { delete(real) }
    }
}
