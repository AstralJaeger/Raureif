import java.io.File
import java.net.URLDecoder
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Checks that every link inside the repository leads to a file and a heading that exist, and that every page of the wiki is
 * on its start page and names the current versions (WIK-3). Links to other sites are not checked.
 */
@DisableCachingByDefault(because = "Links can lead to any file, and it only takes a moment")
abstract class WikiTask : DefaultTask() {
    @get:Internal
    abstract val repository: DirectoryProperty

    /** Name of each mod and its version. */
    @get:Input
    abstract val mods: MapProperty<String, String>

    @get:Input
    abstract val minecraftVersion: Property<String>

    @get:Input
    abstract val neoVersion: Property<String>

    /** Whether to write the versions first. */
    @get:Input
    abstract val write: Property<Boolean>

    private val problems = mutableListOf<String>()

    @TaskAction
    fun run() {
        val root = repository.get().asFile
        val start = root.resolve("wiki/README.md")
        val readme = root.resolve("README.md")
        val pages = root.resolve("wiki").walk().filter { it.extension == "md" && it != start }.sorted().toList()
        if (write.get()) {
            pages.forEach { rewrite(it) { text -> updateVersions(text) } }
            rewrite(readme) { updateReadme(it) }
        }

        val linked = links(start).mapNotNull { target(start, it, root)?.first }.toSet()
        val described = mutableSetOf<String>()
        for (page in pages) {
            val lines = page.readLines()
            if (lines.size < 3 || !lines[0].startsWith("# ") || !isVersionLine(lines[2])) {
                problem(page, root, "must have a title, and then a line such as: ${versionLine(mods.get().keys.take(1))}")
            } else if (lines[2] != updateVersions(lines[2])) {
                problem(page, root, "names other versions than the build. Run ./gradlew updateWiki")
            } else {
                described += namesIn(lines[2])
            }
            if (page !in linked) problem(page, root, "is missing on the start page of the wiki")
        }
        // Only of use if all pages are fine
        if (problems.isEmpty()) (mods.get().keys - described).forEach { problems += "There is no page about $it" }
        val introduction = readme.readText()
        mods.get().keys.filter { it !in introduction }.forEach { problem(readme, root, "does not mention $it") }
        if (introduction != updateReadme(introduction)) {
            problem(readme, root, "names another version of Minecraft or NeoForge than the build. Run ./gradlew updateWiki")
        }

        val texts = pages + start + listOf("README.md", "CHANGELOG.md", "CONTRIBUTING.md", "SECURITY.md").map(root::resolve)
        var count = 0
        for (text in texts) {
            for (link in links(text)) {
                count++
                check(text, link, root)
            }
        }
        // Everything else that sends people to a page
        val others = root.resolve(".github").walk().filter { it.isFile } +
            root.resolve("build-logic/src").walk().filter { it.name.endsWith(".gradle.kts") } +
            listOf(root, root.resolve("bruecken")).asSequence().flatMap { it.listFiles().orEmpty().asSequence() }.map { it.resolve("src/main/templates/META-INF/neoforge.mods.toml") }.filter { it.exists() }
        for (other in others) {
            for (match in OWN_LINK.findAll(other.readText())) {
                count++
                check(other, match.value.replace("\$repoUrl", REPOSITORY), root)
            }
        }
        if (problems.isNotEmpty()) throw GradleException(problems.joinToString("\n", "Problems in the texts:\n"))
        logger.lifecycle("$count links in ${texts.size} texts and other files lead somewhere, ${pages.size} pages have the current versions.")
    }

    private fun problem(file: File, root: File, text: String) {
        problems += "${file.relativeTo(root).invariantSeparatorsPath} $text"
    }

    private fun rewrite(file: File, change: (String) -> String) {
        val old = file.readText()
        val new = change(old)
        if (new != old) file.writeText(new)
    }

    private fun versionLine(names: Collection<String>) = VERSION_START +
        names.joinToString { "$it ${mods.get().getValue(it)}" } + " on Minecraft ${minecraftVersion.get()}"

    private fun namesIn(line: String) =
        line.removePrefix(VERSION_START).substringBeforeLast(" on Minecraft ").split(", ").map { it.substringBeforeLast(' ') }

    private fun isVersionLine(line: String) = line.startsWith(VERSION_START) && " on Minecraft " in line &&
        namesIn(line).all { it in mods.get() }

    private fun updateVersions(text: String) =
        text.lines().joinToString("\n") { if (isVersionLine(it)) versionLine(namesIn(it)) else it }

    private fun updateReadme(text: String) = text
        .replace(MINECRAFT, "Minecraft ${minecraftVersion.get()}")
        .replace(NEOFORGE, "NeoForge ${neoVersion.get()}")

    private fun check(from: File, link: String, root: File) {
        val (file, anchor) = target(from, link, root) ?: return
        val path = file.path.removePrefix(root.path)
        // The second part finds a wrong case, which only some systems forgive.
        if (!file.exists() || file.canonicalFile.path != root.canonicalFile.path + path) {
            problem(from, root, "links to $link, which does not exist")
        } else if (anchor.isNotEmpty() && file.extension == "md" && anchor !in anchors(file)) {
            problem(from, root, "links to $link, but there is no such heading")
        }
    }

    /** The file and the anchor, or null for another site. */
    private fun target(from: File, link: String, root: File): Pair<File, String>? {
        val decoded = URLDecoder.decode(link.replace("+", "%2B"), "UTF-8")
        val path = decoded.substringBefore('#').substringBefore('?')
        val anchor = decoded.substringAfter('#', "")
        val own = OWN_PATH.matchEntire(path)
        return when {
            own != null -> root.resolve(own.groupValues[1]).normalize() to anchor
            SCHEME.containsMatchIn(path) -> null
            path.isEmpty() -> from to anchor
            else -> from.parentFile.resolve(path).normalize() to anchor
        }
    }

    private fun proseLines(file: File): List<String> {
        var isCode = false
        return file.readLines().filter {
            val isFence = it.trimStart().run { startsWith("```") || startsWith("~~~") }
            if (isFence) isCode = !isCode
            !isCode && !isFence
        }
    }

    private fun links(file: File): List<String> {
        val prose = proseLines(file).joinToString("\n") { CODE.replace(it, "") }
        return listOf(LINK, REFERENCE, HTML).flatMap { kind -> kind.findAll(prose).map { it.groupValues[1] } }
    }

    /** As GitHub makes them from the headings. */
    private fun anchors(file: File): Set<String> {
        val anchors = mutableSetOf<String>()
        for (line in proseLines(file)) {
            val heading = HEADING.matchEntire(line) ?: continue
            val name = LINKED_TEXT.replace(heading.groupValues[1], "$1").lowercase()
                .filter { it.isLetterOrDigit() || it in " -_" }.replace(' ', '-')
            var next = name
            var number = 0
            while (!anchors.add(next)) next = "$name-${++number}"
        }
        return anchors
    }

    private companion object {
        const val REPOSITORY = "https://github.com/AstralJaeger/Raureif"
        const val VERSION_START = "[Wiki](../README.md) | Applies to "
        val MINECRAFT = Regex("""Minecraft (\d+(?:\.\d+)+)""")
        val NEOFORGE = Regex("""NeoForge \d+(?:\.\d+)+""")
        val HEADING = Regex("""#{1,6} +(.*?)\s*""")
        val LINKED_TEXT = Regex("""\[([^]]*)]\([^)]*\)""")
        val CODE = Regex("""`[^`]*`""")
        val LINK = Regex("""]\(\s*<?([^)\s>]+)>?[^)]*\)""")
        val REFERENCE = Regex("""^ *\[[^]]+]: *(\S+)""", RegexOption.MULTILINE)
        val HTML = Regex("""(?:href|src)="([^"]+)"""")
        val SCHEME = Regex("""^[a-z][a-z0-9+.-]*:""")
        val OWN_PATH = Regex(Regex.escape(REPOSITORY) + "/(?:blob|tree)/main/(.*)")
        val OWN_LINK = Regex("(?:" + Regex.escape(REPOSITORY) + """|\${'$'}repoUrl)/(?:blob|tree)/main/[^\s"')>]*""")
    }
}
