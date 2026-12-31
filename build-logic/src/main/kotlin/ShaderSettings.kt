import java.io.File
import javax.inject.Inject
import org.gradle.api.Action
import org.gradle.api.Task
import org.gradle.api.file.Directory
import org.gradle.api.provider.Provider

/** Switches a shader pack on, as a player would do it in the menu of Iris. */
abstract class ShaderSettings @Inject constructor(
    private val gameDirectory: Provider<Directory>,
    private val pack: String,
    /** One setting of the pack in each line. Does not have to exist. */
    private val settings: File,
) : Action<Task> {
    override fun execute(task: Task) {
        val game = gameDirectory.get().asFile
        game.resolve("config").mkdirs()
        game.resolve("config/iris.properties").writeText("enableShaders=true\nshaderPack=$pack\ndisableUpdateMessage=true\n")
        if (settings.exists()) {
            settings.copyTo(game.resolve("shaderpacks/$pack.txt"))
        }
    }
}
