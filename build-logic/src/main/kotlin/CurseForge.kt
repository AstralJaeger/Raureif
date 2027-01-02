import groovy.json.JsonOutput
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** The page of a mod at CurseForge. */
data class CurseForgeProject(val id: String, val slug: String)

/** From the gradle.properties of the mod, or null if it has no page. The BOM never has one, because it is only for developers. */
fun Module.curseForge(): CurseForgeProject? {
    val id = values["curseforge_id"].orEmpty()
    if (id.isEmpty() || "mod_id" !in values) return null
    val slug = values["curseforge_slug"].orEmpty()
    if (!id.matches(Regex("[1-9][0-9]*"))) throw GradleException("$folder/gradle.properties: curseforge_id is not a number: $id")
    if (!slug.matches(Regex("[a-z0-9]+(-[a-z0-9]+)*"))) {
        throw GradleException("$folder/gradle.properties: curseforge_slug must be the end of the address of its page, not \"$slug\"")
    }
    return CurseForgeProject(id, slug)
}

private fun Module.names(key: String) = values[key].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }

/**
 * What release.yml sends to CurseForge, or null if the mod has no page there. The fields of `metadata` are those of
 * https://support.curseforge.com/support/solutions/articles/9000197321-curseforge-upload-api
 */
fun curseForgeUpload(module: Module, modules: List<Module>, changelog: String): String? {
    val project = module.curseForge() ?: return null
    val others = modules.filter { it != module }.mapNotNull { it.curseForge() }
    if (others.any { it.id == project.id || it.slug == project.slug }) {
        throw GradleException("${module.folder}/gradle.properties has the page at CurseForge of another mod")
    }
    // For whom a pack has to install it. CurseForge wants at least one of them.
    val environment = module.values["curseforge_environment"]?.split(',') ?: listOf("Client", "Server")
    if (!listOf("Client", "Server").containsAll(environment)) {
        throw GradleException("${module.folder}/gradle.properties: curseforge_environment can be Client, Server or both, not $environment")
    }
    fun page(name: String): String {
        val other = modules.find { it.project == name } ?: throw GradleException("${module.folder}/gradle.properties: there is no mod called $name")
        return other.curseForge()?.slug ?: throw GradleException("${module.title} names ${other.title}, which has no page at CurseForge")
    }
    val othersNeeded = module.names("curseforge_required")
    if (module.isBruecke && othersNeeded.isEmpty()) {
        throw GradleException("${module.folder}/gradle.properties: a Brücke needs curseforge_required, the end of the address of the other mod there")
    }
    val required = listOfNotNull("kern".takeIf { module.oldest(it) != null }).map(::page) + othersNeeded
    // A Brücke already says which of our mods it works with.
    val optional = (module.names("feature_mods") + module.names("curseforge_optional")).map(::page)
    val relations = required.map { mapOf("slug" to it, "type" to "requiredDependency") } +
        optional.map { mapOf("slug" to it, "type" to "optionalDependency") }
    val version = module.version.substringBefore('+')
    val metadata = listOfNotNull(
        "displayName" to module.releaseTitle,
        "releaseType" to if ("-alpha" in version) "alpha" else if ("-beta" in version) "beta" else "release",
        "gameVersionNames" to listOf(module.version.substringAfter("+mc"), "NeoForge", "Java 21") + environment,
        ("relations" to mapOf("projects" to relations)).takeIf { relations.isNotEmpty() },
        "changelogType" to "markdown",
        "changelog" to changelog,
    ).toMap()
    val file = "${module.values["mod_id"]}-${module.version}.jar"
    return JsonOutput.prettyPrint(JsonOutput.toJson(mapOf("project" to project.id, "file" to file, "metadata" to metadata)))
}

/** The same for all mods and without a tag, for .github/curseforge-dry-run.sh. */
@DisableCachingByDefault(because = "It only takes a moment")
abstract class CurseForgeUploads : DefaultTask() {
    @get:Input
    abstract val modules: ListProperty<Module>

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val changelog: RegularFileProperty

    @get:OutputDirectory
    abstract val uploads: DirectoryProperty

    @TaskAction
    fun run() {
        val folder = uploads.get().asFile
        folder.listFiles().orEmpty().forEach { it.delete() }
        for (module in modules.get()) {
            val upload = curseForgeUpload(module, modules.get(), module.changelogEntry(changelog.get().asFile))
            if (upload == null) logger.quiet("${module.title} has no page at CurseForge, so it is left out.")
            else folder.resolve("${module.project}.json").writeText(upload)
        }
    }
}
