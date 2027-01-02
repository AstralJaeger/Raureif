import java.io.File
import java.util.zip.ZipFile
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.IgnoreEmptyDirectories
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** Fails if a file of a release has something in it that does not belong there. */
@DisableCachingByDefault(because = "It only takes a moment")
abstract class CheckStaging : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val staging: DirectoryProperty

    /** Missing for the BOM, which has no jars. */
    @get:Input
    @get:Optional
    abstract val modId: Property<String>

    /** Folders with what a jar may have: the sources and what is made of them. */
    @get:InputFiles
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val own: ConfigurableFileCollection

    /** The same for tests and pictures, of which nothing may be in a jar. They have the same packages. */
    @get:InputFiles
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val tests: ConfigurableFileCollection

    @TaskAction
    fun run() {
        val foreign = names(tests) - names(own)
        val problems = mutableListOf<String>()
        staging.get().asFile.walk().filter { it.isFile }.forEach { file ->
            if (file.extension !in setOf("jar", "zip")) {
                findPath(file.readBytes())?.let { problems += "${file.name} has the path $it" }
                return@forEach
            }
            val allowed = allowed(file.name)
            ZipFile(file).use { zip ->
                zip.entries().asSequence().filter { !it.isDirectory }.forEach { entry ->
                    val where = "${file.name}: ${entry.name}"
                    if (allowed.none { it.matches(entry.name) }) problems += "$where does not belong into this file"
                    if (nameOf(entry.name) in foreign) problems += "$where is only for tests or pictures"
                    findPath(zip.getInputStream(entry).readBytes())?.let { problems += "$where has the path $it" }
                }
            }
        }
        if (problems.isNotEmpty()) {
            throw GradleException("These files must not be released. What may be in them is in CheckStaging.kt:\n${problems.joinToString("\n")}")
        }
    }

    private fun allowed(file: String): List<Regex> {
        val code = "io/github/astraljaeger/raureif/([a-z]+/)+"
        val common = listOf("LICENSE", "NOTICE", "META-INF/MANIFEST\\.MF")
        return (common + when {
            file.endsWith("-presets.zip") -> listOf("[a-z]+/raureif_[a-z_]+-(common|server|client)\\.toml")
            // Whatever the JDK adds to its pages.
            file.endsWith("-javadoc.jar") -> listOf(
                "$code[A-Za-z0-9.-]+\\.html", "[a-z-]+\\.(html|js|svg|css)", "element-list", "legal/[A-Za-z_.]+",
                "resources/[a-z]+\\.png", "script-dir/jquery[a-z0-9.-]+\\.(js|css)",
            )
            else -> listOf(
                code + if (file.endsWith("-sources.jar")) "[A-Za-z0-9-]+\\.java" else "[A-Za-z0-9$-]+\\.class",
                "META-INF/(neoforge\\.mods\\.toml|accesstransformer\\.cfg)",
                "META-INF/services/io\\.github\\.astraljaeger\\.raureif\\.[A-Za-z.]+", "icon\\.png", "kubejs\\.plugins\\.txt",
                "${modId.get()}(\\.[a-z]+)?\\.mixins\\.json", "assets/${modId.get()}/.+\\.(json|png|png\\.mcmeta|ogg)",
                "data/(raureif_[a-z_]+|minecraft|neoforge|c)/.+\\.(json|nbt)",
            )
        }).map(::Regex)
    }

    private fun names(folders: Iterable<File>) = folders.flatMap { folder ->
        folder.walk().filter { it.isFile }.map { nameOf(it.relativeTo(folder).invariantSeparatorsPath) }
    }.toSet()

    /** The same for the source, the classes and the page of a class. */
    private fun nameOf(path: String) =
        if (path.matches(CODE)) path.substringBeforeLast('/') + "/" + path.substringAfterLast('/').substringBefore('.').substringBefore('$') else path

    /** Of the computer that has built it. */
    private fun findPath(content: ByteArray) = HOME.find(String(content, Charsets.ISO_8859_1))?.value

    private companion object {
        val CODE = Regex("io/.+\\.(java|class|html)")
        val HOME = Regex("(/Users/|/home/|[A-Z]:\\\\Users\\\\)[A-Za-z0-9._-]+")
    }
}
