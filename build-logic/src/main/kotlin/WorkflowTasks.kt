import groovy.json.JsonOutput
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** Each entry is a job: its name, and what Gradle has to do. */
@DisableCachingByDefault(because = "It only takes a moment")
abstract class CiPlan : DefaultTask() {
    @get:Input
    abstract val games: MapProperty<String, String>

    /** The same with an older version of Kern. Empty as long as no mod accepts an older one than that of this repository. */
    @get:Input
    abstract val oldest: MapProperty<String, String>

    @get:OutputFile
    abstract val plan: RegularFileProperty

    @TaskAction
    fun run() {
        fun jobs(tasks: Map<String, String>) = JsonOutput.toJson(tasks.map { (name, todo) -> mapOf("name" to name, "tasks" to todo) })
        plan.get().asFile.writeText("mods=${jobs(games.get())}\noldest=${jobs(oldest.get())}\n")
    }
}

/** Stops a release that would be wrong, before anything is built. */
@DisableCachingByDefault(because = "It only takes a moment")
abstract class CheckRelease : DefaultTask() {
    @get:Input
    abstract val tag: Property<String>

    @get:Input
    abstract val modules: ListProperty<Module>

    @get:Input
    abstract val releases: SetProperty<String>

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val changelog: RegularFileProperty

    @get:OutputFile
    abstract val notes: RegularFileProperty

    /** Missing if the mod has no page at CurseForge. */
    @get:OutputFile
    abstract val curseForge: RegularFileProperty

    @get:OutputFile
    abstract val plan: RegularFileProperty

    @TaskAction
    fun run() {
        val wanted = tag.get()
        val module = modules.get().find { it.project == wanted.substringBefore("/v") }
            ?: throw GradleException("$wanted belongs to nothing in this repository")
        if (module.tag != wanted) throw GradleException("The tag is $wanted, but the build would make ${module.tag}")

        // Whatever it needs must be there before it, or nobody could use it.
        val needed = if (module.project == "bom") modules.get().filter { it != module && !it.isBruecke }.map { it.tag }
        else listOfNotNull(module.oldest("kern")?.let { "kern/v$it" })
        val missing = needed - releases.get()
        if (missing.isNotEmpty()) throw GradleException("$wanted needs these releases, so they come first: ${missing.joinToString()}")

        val version = module.version.substringBefore('+')
        val entry = module.changelogEntry(changelog.get().asFile)
        if (entry.isEmpty()) throw GradleException("CHANGELOG.md says nothing below \"## ${module.project} $version\"")
        val others = listOfNotNull("Raureif: Kern".takeIf { module.oldest("kern") != null }, module.title.removePrefix("Brücke ").takeIf { module.isBruecke })
        val files = module.values["mod_id"]?.let { id ->
            "To play, download `$id-${module.version}.jar`. The other files are for developers." +
                if (others.isEmpty()) "" else " You also need ${others.joinToString(" and ")}."
        } ?: "This is only for developers."
        notes.get().asFile.writeText(
            "$files\n\n$entry\n\nGuide and reference for this version: https://github.com/AstralJaeger/Raureif/tree/$wanted#readme\n",
        )
        val upload = curseForgeUpload(module, modules.get(), entry)
        curseForge.get().asFile.apply { if (upload == null) delete() else writeText(upload) }
        val outputs = mapOf(
            "MODULE" to module.project,
            "FOLDER" to module.folder,
            "VERSION" to module.version,
            "TITLE" to module.releaseTitle,
            "NEEDS" to needed.joinToString(" "),
            // Only a Brücke may depend on the download of another mod.
            "OPTIONS" to if (module.isBruecke) "" else "-PwithoutBruecken",
            // Where developers get the files. Worlds may break between alphas, so those are only on GitHub.
            "CHANNEL" to if ("-alpha" in version) "github" else "central",
            // Where players get the mod, besides GitHub.
            "CURSEFORGE" to module.curseForge()?.id.orEmpty(),
        )
        plan.get().asFile.writeText(outputs.map { (name, value) -> "$name=$value\n" }.joinToString(""))
        logger.lifecycle("$wanted can be released.")
    }
}
