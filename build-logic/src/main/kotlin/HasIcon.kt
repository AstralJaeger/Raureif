import javax.inject.Inject
import org.gradle.api.Action
import org.gradle.api.GradleException
import org.gradle.api.Task
import org.gradle.language.jvm.tasks.ProcessResources

/** Fails if the game would show a mod without our icon in its list. */
abstract class HasIcon @Inject constructor(private val icon: String) : Action<Task> {
    override fun execute(task: Task) {
        val resources = (task as ProcessResources).destinationDir
        if (!resources.resolve(icon).isFile) throw GradleException("${task.path} has not found logo/$icon")
        val metadata = resources.resolve("META-INF/neoforge.mods.toml").readLines()
        if ("logoFile = \"$icon\"" !in metadata) throw GradleException("${task.path}: neoforge.mods.toml needs the line logoFile = \"$icon\"")
    }
}
