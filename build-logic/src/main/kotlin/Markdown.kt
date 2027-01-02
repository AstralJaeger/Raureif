import java.io.File
import java.net.URLDecoder

/** What the tasks for the texts of the repository know about Markdown, as GitHub reads it. */
object Markdown {
    const val REPOSITORY = "https://github.com/AstralJaeger/Raureif"

    /**
     * Guide and reference for packs, made from wiki/guide and wiki/packs. This is the only place for the address: the mods take it
     * from here, and checkWiki finds texts with another one. It stays in every released file, so it must never stop working.
     */
    const val WEBSITE = "https://raureif.astraljaeger.dev/"

    /** For developers, made from wiki/dev and wiki/api. */
    const val DEVELOPER_WIKI = "$REPOSITORY/wiki"

    private val HEADING = Regex("""#{1,6} +(.*?)\s*""")
    private val LINKED_TEXT = Regex("""\[([^]]*)]\([^)]*\)""")
    private val CODE = Regex("""`[^`]*`""")
    private val LINK = Regex("""]\(\s*<?([^)\s>]+)>?[^)]*\)""")
    private val REFERENCE = Regex("""^ *\[[^]]+]: *(\S+)""", RegexOption.MULTILINE)
    private val HTML = Regex("""(?:href|src)="([^"]+)"""")
    private val SCHEME = Regex("""^[a-z][a-z0-9+.-]*:""")
    private val OWN_PATH = Regex(Regex.escape(REPOSITORY) + "/(?:blob|tree)/main/(.*)")
    private val WEB_PATH = Regex(Regex.escape(WEBSITE) + "(?:((?:guide|packs)/[a-z-]+)/)?")
    private val WIKI_PATH = Regex(Regex.escape(DEVELOPER_WIKI) + "(?:/([^/]+))?")

    /** A link to the repository, the website or the developer wiki in any file. */
    val OWN_LINK = Regex(
        Regex.escape(REPOSITORY) + """/(?:blob|tree)/main/[^\s"')>]*|""" +
            Regex.escape(WEBSITE) + """[^\s"')>]*|""" + Regex.escape(DEVELOPER_WIKI) + """(?:/[^\s"')>]*)?(?=[\s"')>]|$)""",
    )

    /** Any address where the website is, was or could be. */
    val ANY_WEBSITE = Regex("""https?://[a-z.]*astraljaeger\.(?:dev|github\.io)[^\s"')>]*""", RegexOption.IGNORE_CASE)

    /** The first heading. */
    fun title(page: File) = page.useLines { it.first() }.removePrefix("# ")

    /** How the GitHub wiki calls a page. It shows that as the title, with spaces. */
    fun wikiName(page: File) = if (page.name == "README.md") "Home"
    else title(page).filter { it.isLetterOrDigit() || it in " -" }.replace(' ', '-')

    fun developerPages(root: File): List<File> =
        listOf("wiki/dev", "wiki/api").flatMap { root.resolve(it).listFiles().orEmpty().sorted() }.filter { it.extension == "md" }

    fun links(file: File): List<String> {
        val prose = proseLines(file).joinToString("\n") { CODE.replace(it, "") }
        return listOf(LINK, REFERENCE, HTML).flatMap { kind -> kind.findAll(prose).map { it.groupValues[1] } }
    }

    /** The same text with other links. Code stays as it is. */
    fun mapLinks(text: String, change: (String) -> String): String {
        fun map(prose: String) = listOf(LINK, HTML).fold(prose) { changed, kind ->
            kind.replace(changed) { match -> match.value.replace(match.groupValues[1], change(match.groupValues[1])) }
        }
        var isCode = false
        return text.lines().joinToString("\n") { line ->
            if (isFence(line)) isCode = !isCode
            if (isCode || isFence(line)) return@joinToString line
            // The parts between pieces of code, and those again.
            val code = CODE.findAll(line).map { it.value }.toList() + ""
            line.split(CODE).zip(code).joinToString("") { (prose, piece) -> map(prose) + piece }
        }
    }

    /** The code of all blocks in a language. */
    fun blocks(file: File, language: String): List<String> {
        val blocks = mutableListOf<String>()
        var block: StringBuilder? = null
        for (line in file.readLines()) {
            when {
                block == null && line.trim() == "```$language" -> block = StringBuilder()
                block != null && isFence(line) -> { blocks += block.toString(); block = null }
                else -> block?.appendLine(line)
            }
        }
        return blocks
    }

    /** As GitHub makes them from the headings. */
    fun anchors(file: File): Set<String> {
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

    /** The file in the repository and the anchor, or null for another site. Also for a page that the website or the wiki shows. */
    fun target(from: File, link: String, root: File): Pair<File, String>? {
        val decoded = URLDecoder.decode(link.replace("+", "%2B"), "UTF-8")
        val path = decoded.substringBefore('#').substringBefore('?')
        val anchor = decoded.substringAfter('#', "")
        OWN_PATH.matchEntire(path)?.let { return root.resolve(it.groupValues[1]).normalize() to anchor }
        WEB_PATH.matchEntire(path)?.groupValues?.get(1)?.let { page ->
            return root.resolve(if (page.isEmpty()) "website/start/index.md" else "wiki/$page.md") to anchor
        }
        WebsitePages.OVERVIEWS.entries.find { path == "$WEBSITE${it.value}/" }?.let { return root.resolve("wiki/README.md") to it.key }
        if (path == TestPack.ADDRESS || (TestPack.ZIPS.values + TestPack.EVENING + TestPack.SHORT_YEAR).any { path == TestPack.ADDRESS + it }) {
            return root.resolve("website/start/rpt/index.md") to anchor
        }
        if (path.startsWith(WEBSITE)) return root.resolve("wiki").resolve(path.removePrefix(WEBSITE)) to anchor
        WIKI_PATH.matchEntire(path)?.groupValues?.get(1)?.let { name ->
            val page = developerPages(root).find { wikiName(it) == name.ifEmpty { "Home" } }
            return (page ?: root.resolve("wiki/dev/$name")) to anchor
        }
        return when {
            SCHEME.containsMatchIn(path) -> null
            path.isEmpty() -> from to anchor
            else -> from.parentFile.resolve(path).normalize() to anchor
        }
    }

    private fun isFence(line: String) = line.trimStart().run { startsWith("```") || startsWith("~~~") }

    private fun proseLines(file: File): List<String> {
        var isCode = false
        return file.readLines().filter {
            if (isFence(it)) isCode = !isCode
            !isCode && !isFence(it)
        }
    }
}
