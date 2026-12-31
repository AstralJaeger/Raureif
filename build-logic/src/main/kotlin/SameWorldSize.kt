import javax.inject.Inject
import org.gradle.api.Action
import org.gradle.api.Task
import org.gradle.api.file.Directory
import org.gradle.api.provider.Provider

/** Lets Weite keep the usual size of biomes, and Wege build nothing. Otherwise the world would not be the same as without Raureif. */
abstract class SameWorldSize @Inject constructor(private val gameDirectory: Provider<Directory>) : Action<Task> {
    override fun execute(task: Task) {
        val config = gameDirectory.get().asFile.resolve("config")
        config.mkdirs()
        config.resolve("raureif_weite-common.toml")
            .writeText("[size]\nclimate = 1.0\nmountains = 1.0\ncontinents = 1.0\n[start]\nmild = false\n")
        config.resolve("raureif_wege-common.toml").writeText("[remains]\nenabled = false\n")
    }
}
