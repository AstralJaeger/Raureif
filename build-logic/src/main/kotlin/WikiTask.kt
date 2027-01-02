import java.io.File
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
 * Checks that every link inside the repository leads to a file and a heading that exist, that every page can be found, that the
 * pages for players, packs and the API name the current versions (WIK-3), that each recipe has a picture and all pictures exist, and that
 * Java code for developers is real code. Links to other sites are not checked.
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
        val developers = root.resolve("wiki/dev/README.md")
        val readme = root.resolve("README.md")
        val all = root.resolve("wiki").walk().filter { it.extension == "md" && it.name != "README.md" }.sorted().toList()
        // Those about the repository itself belong to no version.
        val (aboutCode, pages) = all.partition { it.parentFile == developers.parentFile }
        val pictures = GamePictures(root.resolve(GamePictures.LIST))
        if (write.get()) {
            pages.forEach { rewrite(it) { text -> pictures.update(updateVersions(text)) } }
            rewrite(readme) { updateReadme(it) }
        }

        val linked = linkedFrom(start, root)
        val linkedForDevelopers = linkedFrom(developers, root)
        val menu = root.resolve("website/zensical.toml").readText()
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
            checkPictures(page, root, pictures)
            if (page.parentFile.name == "api") {
                if (page !in linkedForDevelopers) problem(page, root, "is missing in wiki/dev/README.md")
            } else {
                if (page !in linked) problem(page, root, "is missing on the start page of the wiki")
                if ("\"${page.parentFile.name}/${page.name}\"" !in menu) problem(page, root, "is missing in the menu in website/zensical.toml")
                lines.filter(FLAT_LIST::containsMatchIn).forEach {
                    problem(page, root, "has a list in a list with less than 4 spaces, which the website does not show as one: $it")
                }
            }
        }
        val shown = pages.filter { it.parentFile.name == "guide" }
            .flatMap { page -> GamePictures.LINK.findAll(page.readText()).map { it.groupValues[3] } }.toSet()
        for ((recipe, name) in GamePictures.ofRecipes(root)) {
            if (name !in shown && name !in pictures.missing) {
                problem(recipe, root, "has no picture in the guide. Show $name there, or write \"missing $name\" into ${GamePictures.LIST}")
            }
        }
        for (page in aboutCode) {
            val lines = page.readLines()
            if (lines.size < 3 || !lines[0].startsWith("# ") || lines[2] != DEVELOPER_LINE) {
                problem(page, root, "must have a title, and then the line: $DEVELOPER_LINE")
            }
            if (page !in linkedForDevelopers) problem(page, root, "is missing in wiki/dev/README.md")
        }
        // Only of use if all pages are fine
        if (problems.isEmpty()) (mods.get().keys - described).forEach { problems += "There is no page about $it" }
        val introduction = readme.readText()
        mods.get().keys.filter { it !in introduction }.forEach { problem(readme, root, "does not mention $it") }
        if (introduction != updateReadme(introduction)) {
            problem(readme, root, "names another version of Minecraft or NeoForge than the build. Run ./gradlew updateWiki")
        }

        checkCode(root)

        val texts = all + start + developers + listOf("README.md", "CHANGELOG.md", "CONTRIBUTING.md", "SECURITY.md").map(root::resolve)
        var count = 0
        for (text in texts) {
            for (link in Markdown.links(text)) {
                count++
                check(text, link, root)
            }
        }
        // Everything else that sends people to a page
        val others = root.resolve(".github").walk().filter { it.isFile } + root.resolve("website/start").walk().filter { it.extension == "md" } +
            root.resolve("website/zensical.toml") + root.resolve("build-logic/src").walk().filter { it.name.endsWith(".gradle.kts") } +
            listOf(root, root.resolve("bruecken")).asSequence().flatMap { it.listFiles().orEmpty().asSequence() }.map { it.resolve("src/main/templates/META-INF/neoforge.mods.toml") }.filter { it.exists() }
        for (other in others) {
            val text = NAMES.entries.fold(other.readText()) { text, (name, address) -> text.replace(name, address) }
            for (match in Markdown.OWN_LINK.findAll(text)) {
                count++
                check(other, match.value, root)
            }
        }
        for (text in texts + others) {
            Markdown.ANY_WEBSITE.findAll(text.readText()).map { it.value }.filter { !it.startsWith(Markdown.WEBSITE) }
                .forEach { problem(text, root, "names $it, but the website is at ${Markdown.WEBSITE}") }
        }
        if (problems.isNotEmpty()) throw GradleException(problems.joinToString("\n", "Problems in the texts:\n"))
        logger.lifecycle("$count links in ${texts.size} texts and other files lead somewhere, ${pages.size} pages have the current versions.")
    }

    private fun checkPictures(page: File, root: File, pictures: GamePictures) {
        for (link in GamePictures.LINK.findAll(page.readText())) {
            val (text, tag, name) = link.destructured
            when {
                text.isBlank() -> problem(page, root, "does not say what is in the picture $name")
                name !in pictures.hashes -> problem(page, root, "shows $name, which is not in ${GamePictures.LIST}. See wiki/dev/taking-pictures.md")
                tag != pictures.tag -> problem(page, root, "shows $name of $tag instead of ${pictures.tag}. Run ./gradlew updateWiki")
            }
        }
    }

    /**
     * Java code for developers must be a part of a file that the build compiles, so that nobody copies something that does not
     * work. And each example must be shown as a whole. Spaces at the beginning of a line do not matter.
     */
    private fun checkCode(root: File) {
        fun lines(code: String) = code.trim().lines().joinToString("\n") { it.trim() }
        val sources = root.walk().onEnter { it.name !in SKIPPED }.filter { it.extension == "java" }.associateWith { lines(it.readText()) }
        val shown = Markdown.developerPages(root).associateWith { page -> Markdown.blocks(page, "java").map(::lines) }
        for ((page, blocks) in shown) {
            for (block in blocks) {
                if (sources.values.none { block in it }) {
                    problem(page, root, "shows Java code that is in no source file: ${block.lineSequence().first()}")
                }
            }
        }
        val examples = sources.filterKeys { it.parentFile.name == "example" }
        if (examples.isEmpty()) problems += "There are no examples for the API any more"
        for ((file, code) in examples) {
            val example = code.substring(code.indexOf(EXAMPLE).coerceAtLeast(0))
            if (shown.values.none { example in it }) problem(file, root, "is shown on no page of wiki/api, or not as it is now")
        }
    }

    private fun linkedFrom(page: File, root: File) = Markdown.links(page).mapNotNull { Markdown.target(page, it, root)?.first }.toSet()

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
        val (file, anchor) = Markdown.target(from, link, root) ?: return
        val path = file.path.removePrefix(root.path)
        // The second part finds a wrong case, which only some systems forgive.
        if (!file.exists() || file.canonicalFile.path != root.canonicalFile.path + path) {
            problem(from, root, "links to $link, which does not exist")
        } else if (anchor.isNotEmpty() && file.extension == "md" && anchor !in Markdown.anchors(file)) {
            problem(from, root, "links to $link, but there is no such heading")
        }
    }

    companion object {
        const val WIKI_LINK = "[Wiki](../README.md) | "
        const val DEVELOPER_LINE = "[Developer wiki](README.md)"
        private const val VERSION_START = WIKI_LINK + "Applies to "
        private const val EXAMPLE = "// In the constructor of your mod"

        /** How scripts and templates write addresses. */
        private val NAMES = mapOf(
            "\$repoUrl" to Markdown.REPOSITORY,
            "\${website}" to Markdown.WEBSITE,
            "\${Markdown.DEVELOPER_WIKI}" to Markdown.DEVELOPER_WIKI,
        )
        private val SKIPPED = setOf("build", ".git", ".gradle", "run", "playtest")
        private val FLAT_LIST = Regex("""^ {1,3}(?:[-*]|\d+\.) """)
        private val MINECRAFT = Regex("""Minecraft (\d+(?:\.\d+)+)""")
        private val NEOFORGE = Regex("""NeoForge \d+(?:\.\d+)+""")
    }
}
