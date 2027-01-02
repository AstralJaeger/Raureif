import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URI
import java.security.MessageDigest
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.work.DisableCachingByDefault

/** Takes pages from the folder wiki to a place where people read them. There, links that only work in the repository need another form. */
abstract class PublishedPages : DefaultTask() {
    @get:Internal
    abstract val repository: DirectoryProperty

    @get:OutputDirectory
    abstract val pages: DirectoryProperty

    @get:Internal
    protected val root: File get() = repository.get().asFile

    protected fun emptyFolder() = pages.get().asFile.also {
        it.deleteRecursively()
        it.mkdirs()
    }

    /**
     * The same text with links that work outside of the repository, and without the way back to the start page in the third line.
     *
     * @param near the way to another page that is published together with this one, or null
     */
    protected fun convert(page: File, near: (File) -> String?): String {
        val text = page.readText().replaceFirst(WikiTask.WIKI_LINK, "").replaceFirst(WikiTask.DEVELOPER_LINE + "\n\n", "")
        return Markdown.mapLinks(text) { link ->
            val (file, anchor) = Markdown.target(page, link, root) ?: return@mapLinks link
            val overview = WebsitePages.OVERVIEWS[anchor]?.takeIf { file == root.resolve("wiki/README.md") }
            val end = if (anchor.isEmpty()) "" else "#$anchor"
            when {
                overview != null -> near(root.resolve("wiki/$overview/index.md")) ?: "${Markdown.WEBSITE}$overview/"
                file == page -> end
                else -> (near(file) ?: address(file)) + end
            }
        }
    }

    /** Where everybody finds a file of the repository. */
    private fun address(file: File): String {
        val path = file.relativeTo(root).invariantSeparatorsPath
        return when {
            path == "wiki/README.md" -> Markdown.WEBSITE
            path.startsWith("wiki/guide/") || path.startsWith("wiki/packs/") ->
                Markdown.WEBSITE + path.removePrefix("wiki/").removeSuffix(".md") + "/"
            file in Markdown.developerPages(root) -> Markdown.DEVELOPER_WIKI + if (file.name == "README.md") "" else "/" + Markdown.wikiName(file)
            else -> "${Markdown.REPOSITORY}/${if (file.isDirectory) "tree" else "blob"}/main/$path"
        }
    }
}

/**
 * What Zensical makes the website of: the guide, the reference for packs, and the start page, without the pictures. Next to this
 * folder are its settings.
 */
@UntrackedTask(because = "Links can lead to any file, and it only takes a moment")
abstract class WebsitePages : PublishedPages() {
    /** Where the website will be. Only the page for wrong addresses and search engines need it, all other links are relative. */
    @get:Input
    abstract val address: Property<String>

    @TaskAction
    fun run() {
        val target = emptyFolder()
        val settings = root.resolve("website/zensical.toml").readText()
        target.resolveSibling("zensical.toml").writeText(settings.replace("@address@", address.get()))
        root.resolve("website/theme").copyRecursively(target.resolveSibling("theme"), overwrite = true)
        root.resolve("website/start").copyRecursively(target)
        root.resolve("logo/icon.svg").copyTo(target.resolve("assets/icon.svg"))
        val list = root.resolve("wiki/README.md")
        for ((heading, folder) in OVERVIEWS) {
            val near = { other: File ->
                other.takeIf { it.parentFile.name in OVERVIEWS.values }?.relativeTo(root.resolve("wiki/$folder"))?.invariantSeparatorsPath
            }
            val to = target.resolve(folder).apply { mkdirs() }
            for (page in root.resolve("wiki/$folder").listFiles().orEmpty()) {
                // The third line says for which versions the page is, and looks less important than the rest.
                val text = GamePictures.LINK.replace(convert(page, near)) { "![${it.groupValues[1]}](../pictures/${it.groupValues[3]}){ loading=lazy }" }
                to.resolve(page.name).writeText(text.replaceFirst(APPLIES, "$0\n{ .applies }") + linkToChange(page))
            }
            val section = convert(list, near).split(Regex("^## ", RegexOption.MULTILINE))
                .single { it.lowercase().startsWith(heading.replace('-', ' ') + "\n") }
            to.resolve("index.md").writeText("# $section" + linkToChange(list))
        }
    }

    private fun linkToChange(page: File) = "\n\nSomething is wrong or missing? [Report it](${Markdown.REPOSITORY}/issues/new/choose), or " +
        "[change this page](${Markdown.REPOSITORY}/edit/main/${page.relativeTo(root).invariantSeparatorsPath}) on GitHub.\n{ .applies }\n"

    companion object {
        /** The two lists of wiki/README.md, and the folders whose first page they are on the website. */
        val OVERVIEWS = mapOf("guide-for-players" to "guide", "reference-for-pack-makers" to "packs")

        private val APPLIES = Regex("^Applies to .+$", RegexOption.MULTILINE)
    }
}

/** The pages of the GitHub wiki, with its menu. */
@UntrackedTask(because = "Links can lead to any file, and it only takes a moment")
abstract class DeveloperWikiPages : PublishedPages() {
    @TaskAction
    fun run() {
        val target = emptyFolder()
        val all = Markdown.developerPages(root)
        all.groupBy(Markdown::wikiName).filterValues { it.size > 1 }.keys.forEach { throw GradleException("Two pages are called $it") }
        for (page in all) {
            val path = page.relativeTo(root).invariantSeparatorsPath
            // GitHub already shows the name of the page as its title.
            val text = convert(page) { null }.substringAfter("\n").trim()
            target.resolve("${Markdown.wikiName(page)}.md").writeText(
                "$text\n\n---\n\n*This page is made from [$path](${Markdown.REPOSITORY}/blob/main/$path). Please change it there, in a pull " +
                    "request. What is changed here is lost with the next update.*\n",
            )
        }
        target.resolve("_Sidebar.md").writeText(menu())
    }

    /** From the start page: its headings, and the first link of each line in a list. */
    private fun menu(): String {
        val start = root.resolve("wiki/dev/README.md")
        val lines = convert(start) { null }.lines().mapNotNull { line ->
            when {
                line.startsWith("## ") -> "\n**${line.removePrefix("## ")}**\n"
                ENTRY.containsMatchIn(line) -> "- " + ENTRY.find(line)!!.groupValues[1]
                else -> null
            }
        }
        return "[Start](${Markdown.DEVELOPER_WIKI})\n${lines.joinToString("\n")}\n\n**Elsewhere**\n\n" +
            "- [Website for players and packs](${Markdown.WEBSITE})\n- [Code](${Markdown.REPOSITORY})\n"
    }

    private companion object {
        val ENTRY = Regex("""^(?:-|\d+\.) (\[[^]]+]\([^)]+\))""")
    }
}

/**
 * Gets the pictures of the game for the website from a pre-release. They are in no folder of the repository. Photos become smaller.
 * Menus stay as they are, because they are small and each of their pixels counts.
 */
@DisableCachingByDefault(because = "It is mostly a download")
abstract class WebsitePictures : DefaultTask() {
    /** First the tag of the pre-release, then a line for each picture with its SHA-256 and its name. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val list: RegularFileProperty

    @get:OutputDirectory
    abstract val pictures: DirectoryProperty

    @TaskAction
    fun run() {
        val all = GamePictures(list.get().asFile)
        for ((name, hash) in all.hashes) {
            val content = URI(all.address(name)).toURL().openStream().use { it.readBytes() }
            val actual = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }
            if (actual != hash) throw GradleException("$name of ${all.tag} is not the picture that ${list.get().asFile} names: $actual")
            if (name.endsWith(".png")) {
                pictures.get().asFile.resolve(name).writeBytes(content)
                continue
            }
            val picture = ImageIO.read(ByteArrayInputStream(content))
            for (width in WIDTHS) write(shrink(picture, width), pictures.get().asFile.resolve("${name.removeSuffix(".jpg")}-$width.jpg"))
        }
    }

    /** By halves, because one large step would leave out pixels. */
    private fun shrink(picture: BufferedImage, width: Int): BufferedImage {
        var current = picture
        while (current.width > width) {
            val next = maxOf(width, current.width / 2)
            val smaller = BufferedImage(next, Math.round(current.height * (next / current.width.toFloat())), BufferedImage.TYPE_INT_RGB)
            smaller.createGraphics().apply {
                setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                drawImage(current, 0, 0, smaller.width, smaller.height, null)
                dispose()
            }
            current = smaller
        }
        return current
    }

    private fun write(picture: BufferedImage, file: File) {
        val writer = ImageIO.getImageWritersByFormatName("jpg").next()
        val options = writer.defaultWriteParam.apply {
            compressionMode = ImageWriteParam.MODE_EXPLICIT
            compressionQuality = 0.82f
        }
        file.delete()
        ImageIO.createImageOutputStream(file).use {
            writer.output = it
            writer.write(null, IIOImage(picture, null, null), options)
        }
        writer.dispose()
    }

    private companion object {
        /** For phones and for computers. */
        val WIDTHS = listOf(640, 1280)
    }
}
