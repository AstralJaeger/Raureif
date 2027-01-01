import java.io.File
import java.util.Properties
import org.gradle.api.Project

/** Something with a version and a tag of its own: a mod, a Brücke or the BOM. */
data class Module(val project: String, val folder: String, val version: String, val values: Map<String, String>) : java.io.Serializable {
    val isBruecke get() = "other_mod" in values

    /** As people call it, such as Wetter or Brücke Create. */
    val title get() = values["mod_name"]?.removePrefix("Raureif: ") ?: "BOM"

    val releaseTitle get() = "${values["mod_name"] ?: "Raureif: BOM"} ${version.substringBefore('+')} for Minecraft ${version.substringAfter("+mc")}"

    val tag get() = tag(version)

    fun tag(version: String) = "$project/v$version"

    /** What CHANGELOG.md says about this version, or nothing. */
    fun changelogEntry(changelog: File) = changelog.readLines().dropWhile { it != "## $project ${version.substringBefore('+')}" }.drop(1)
        .takeWhile { !it.startsWith("## ") }.joinToString("\n").trim()

    /** The oldest version of another Raureif mod that this one accepts, or null if it does not need that mod. */
    fun oldest(other: String): String? {
        val range = values["${other}_version_range"] ?: return null
        require(range.startsWith("[")) { "$folder/gradle.properties: ${other}_version_range must begin with a version: $range" }
        return range.drop(1).substringBefore(',').substringBefore(']') + version.substring(version.indexOf('+'))
    }
}

/** All that are part of this build, so a new one is never forgotten. */
fun Project.modules(): List<Module> = rootProject.subprojects.mapNotNull { module ->
    val file = module.projectDir.resolve("gradle.properties")
    val values = Properties().apply { if (file.exists()) file.inputStream().use(::load) }.map { (key, value) -> "$key" to "$value" }.toMap()
    val version = values["mod_version"] ?: values["bom_version"] ?: return@mapNotNull null
    val minecraft = rootProject.providers.gradleProperty("minecraft_version").get()
    Module(module.name, module.projectDir.relativeTo(rootDir).invariantSeparatorsPath, "$version+mc$minecraft", values)
}.sortedBy { it.project }

private fun Project.git(vararg arguments: String) = providers.exec {
    workingDir = rootDir
    commandLine(listOf("git") + arguments)
    isIgnoreExitValue = true
}

/** The tags of all releases. Without the history, there would be none, and a check would pass that has looked at nothing. */
fun Project.releaseTags(): Set<String> {
    check(git("rev-parse", "--is-shallow-repository").standardOutput.asText.get().trim() == "false") {
        "This needs the whole history of the repository, with its tags"
    }
    return git("tag", "--list", "*/v*").standardOutput.asText.get().lines().filter { it.isNotBlank() }.toSet()
}

/** The last release before this commit, or null. A tag of the commit itself does not count, because that is what is released now. */
fun Project.lastRelease(module: String): String? {
    if (releaseTags().none { it.startsWith("$module/v") }) return null
    val found = git("describe", "--tags", "--abbrev=0", "--match", "$module/v*", "HEAD^")
    return found.standardOutput.asText.get().trim().removePrefix("$module/v").takeIf { it.isNotEmpty() }
}

/** The files of our own releases on GitHub. Unlike GitHub Packages, everybody can download them without an account. */
fun Project.releasedFiles() {
    val url = providers.gradleProperty("releasesUrl").getOrElse("https://github.com/AstralJaeger/Raureif/releases/download")
    val modules = modules().map { it.project }
    repositories.exclusiveContent {
        forRepository {
            repositories.ivy {
                name = "Releases"
                setUrl(url)
                patternLayout { artifact("[organisation]/v[revision]/[artifact]-[revision].[ext]") }
                metadataSources { artifact() }
            }
        }
        filter { modules.forEach { includeGroup(it) } }
    }
}

/** @param artifact such as raureif_kern or raureif_kern-api */
fun released(module: String, artifact: String, version: String) = "$module:$artifact:$version@jar"

/**
 * With -PoldestKern, the version of another Raureif mod that a mod is tested with: the oldest one that it accepts. Null if that
 * is the one in this repository, or if it was never released.
 */
fun Project.oldestToTest(module: Module, other: String): String? {
    val oldest = module.oldest(other) ?: return null
    val current = modules().single { it.project == other }
    return oldest.takeIf { it != current.version && current.tag(it) in releaseTags() }
}
