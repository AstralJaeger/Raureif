import java.io.ByteArrayOutputStream
import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations

/**
 * Compares the API of a mod with its last release. It fails if something is gone that other mods may already use, unless the new
 * version is one that may do that: 2.0.0 after 1.x, or 0.2.0 after 0.1.x, as the version ranges of our own mods expect. What is
 * marked as experimental may always change, and is only in the report. Does nothing as long as there is no release.
 */
@CacheableTask
abstract class CheckApi : DefaultTask() {
    @get:Classpath
    abstract val tool: ConfigurableFileCollection

    /** Of the last release, or empty. */
    @get:Classpath
    abstract val old: ConfigurableFileCollection

    @get:Classpath
    abstract val new: ConfigurableFileCollection

    @get:Input
    @get:Optional
    abstract val oldVersion: Property<String>

    @get:Input
    abstract val newVersion: Property<String>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @get:Inject
    abstract val processes: ExecOperations

    @TaskAction
    fun run() {
        val before = oldVersion.orNull
        if (before == null) {
            write("There is no release yet, so there is nothing to compare.")
            return
        }
        val now = newVersion.get()
        val changes = compare("--only-modified").second
        val (isBroken, broken) = compare("--only-incompatible", "--exclude", EXPERIMENTAL, "--error-on-binary-incompatibility")
        val text = "Since $before:\n\n```\n$changes\n```"
        if (!isBroken) {
            write(text)
        } else if (line(before) != line(now)) {
            write("$text\n\nThis breaks other mods, which version $now may do. The changelog must say how to change them.")
        } else {
            write("$text\n\n**This breaks other mods:**\n\n```\n$broken\n```")
            throw GradleException(
                "The API of $now no longer fits to mods that were made for $before:\n$broken\n" +
                    "Keep the old methods and mark them as deprecated, or raise ${if (now.startsWith("0.")) "the second" else "the first"} number of the version.",
            )
        }
    }

    private fun write(text: String) {
        report.get().asFile.writeText("### ${report.get().asFile.nameWithoutExtension}\n\n$text\n")
        logger.lifecycle("$path: ${text.lineSequence().first()}")
    }

    private fun compare(vararg options: String): Pair<Boolean, String> {
        val output = ByteArrayOutputStream()
        val errors = ByteArrayOutputStream()
        val result = processes.javaexec {
            classpath = tool
            mainClass.set("japicmp.JApiCmp")
            args("--old", old.singleFile, "--new", new.singleFile, "--ignore-missing-classes", *options)
            standardOutput = output
            errorOutput = errors
            isIgnoreExitValue = true
        }
        val text = output.toString(Charsets.UTF_8).lines()
            .filterNot { line -> listOf("Comparing ", "WARNING:", "See '--help'").any(line::startsWith) }.joinToString("\n").trim()
        // It also ends with an error if it could not compare anything.
        if (result.exitValue != 0 && INCOMPATIBLE !in text) throw GradleException("The API could not be compared:\n$text\n$errors")
        return (result.exitValue != 0) to text
    }

    /** Versions with the same one must stay compatible. */
    private fun line(version: String) = version.split('.').let { if (it[0] == "0") it.take(2) else it.take(1) }

    private companion object {
        const val EXPERIMENTAL = "@org.jetbrains.annotations.ApiStatus\$Experimental"
        const val INCOMPATIBLE = "!" // before each line with something that is gone
    }
}
