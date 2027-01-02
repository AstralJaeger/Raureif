import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import org.gradle.api.Action
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.artifacts.Configuration
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault

// The modpack "Raureif: Public Test", see wiki/dev/test-pack.md.

/** A line of rpt/raureif.txt. Without a hash, the mod is not released yet. */
data class PackedRelease(val mod: String, val version: String, val hash: String?) : java.io.Serializable {
    val id get() = "raureif_${mod.replace('-', '_')}"
}

fun readPackedReleases(list: File) = list.readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map {
    val parts = it.trim().split(Regex("\\s+"))
    when {
        parts.size == 2 && parts[1] == "missing" -> PackedRelease(parts[0], parts[1], null)
        parts.size == 3 -> PackedRelease(parts[0], parts[1], parts[2])
        else -> throw GradleException("Wrong line in $list: $it")
    }
}

/**
 * Writes the pack in the format of packwiz: links and hashes for each mod, and our own scripts and data as they are. Players have the
 * address of pack.toml in their launcher, so that file must never move.
 */
@DisableCachingByDefault(because = "It only writes a few small files")
abstract class TestPack : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mods: RegularFileProperty

    /** packtest/mods.txt and pictures/mods.txt, so that players get what our tests and pictures use. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val tested: ConfigurableFileCollection

    @get:Input
    abstract val releases: ListProperty<PackedRelease>

    /** Jars of this build instead of releases that are missing. Only for tests. Without them, a missing release is an error. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val unreleased: ConfigurableFileCollection

    /** Scripts and data that are copied into the folder of the game. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val content: DirectoryProperty

    /** Names all mods with their authors. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val page: RegularFileProperty

    @get:Input
    abstract val packVersion: Property<String>

    @get:Input
    abstract val minecraftVersion: Property<String>

    @get:Input
    abstract val neoVersion: Property<String>

    @get:OutputDirectory
    abstract val pack: DirectoryProperty

    /** The lines of index.toml. */
    private val index = StringBuilder("hash-format = \"sha256\"\n")

    @TaskAction
    fun run() {
        val pins = readPinnedMods(mods.get().asFile)
        val others = pins.filter { it.set == "both" || it.set == "client" }
        check(others, pins)
        pack.get().asFile.deleteRecursively()

        for (mod in others) link("mods/${mod.project}", mod.file, mod.set, mod.address, mod.hash)
        for (release in releases.get()) {
            val file = "${release.id}-${release.version}.jar"
            if (release.hash != null) {
                // As GitHub writes it
                val address = "${Markdown.REPOSITORY}/releases/download/${release.mod}/v${release.version}/$file".replace("+", "%2B")
                link("mods/${release.mod}", file, "both", address, release.hash)
            } else {
                val jar = unreleased.single { it.name.startsWith("${release.id}-") }
                add("mods/${jar.name}", jar.readBytes())
            }
        }
        val neoForge = pins.single { it.set == "neoforge" }
        link("neoforge", neoForge.file, "server", "https://maven.neoforged.net/releases/net/neoforged/neoforge/${neoForge.version}/${neoForge.file}", neoForge.hash)
        val folder = content.get().asFile
        for (file in folder.walk().filter { it.isFile }.sortedBy { it.invariantSeparatorsPath }) {
            val text = file.readText().replace("@version@", packVersion.get()).replace("@address@", ADDRESS)
            add(file.relativeTo(folder).invariantSeparatorsPath, text.toByteArray())
        }

        write("index.toml", index.toString().toByteArray())
        write(
            "pack.toml",
            """
            name = "Raureif: Public Test"
            version = "${packVersion.get()}"
            pack-format = "packwiz:1.1.0"

            [index]
            file = "index.toml"
            hash-format = "sha256"
            hash = "${sha256(index.toString().toByteArray())}"

            [versions]
            minecraft = "${minecraftVersion.get()}"
            neoforge = "${neoVersion.get()}"

            """.trimIndent().toByteArray(),
        )
    }

    private fun check(others: List<PinnedMod>, pins: List<PinnedMod>) {
        val problems = mutableListOf<String>()
        val missing = releases.get().filter { it.hash == null }.map { it.mod }
        if (unreleased.isEmpty && missing.isNotEmpty()) {
            problems += "These are not released yet, so the pack cannot be published: ${missing.joinToString()}. Run rpt/take-releases.sh"
        }
        if (!VERSION.matches(packVersion.get())) problems += "rpt/version.txt must be <world>.<update>, such as 1.1"
        if (pins.single { it.set == "neoforge" }.version != neoVersion.get()) {
            problems += "rpt/mods.txt has another NeoForge than gradle.properties, which is ${neoVersion.get()}"
        }
        val inTests = tested.flatMap { readPinnedMods(it) }.associateBy { it.project }
        for (mod in others) {
            val other = inTests[mod.project] ?: continue
            if (other.hash != mod.hash) problems += "${mod.project} is ${mod.file} in rpt/mods.txt, but ${other.file} in our tests"
        }
        val named = MODRINTH.findAll(page.get().asFile.readText()).map { it.groupValues[1] }.toSet()
        val wanted = others.map { it.project }.toSet()
        (wanted - named).forEach { problems += "website/start/rpt/index.md does not name $it and its authors" }
        (named - wanted).forEach { problems += "website/start/rpt/index.md names $it, which is not in the pack" }
        if (problems.isNotEmpty()) throw GradleException(problems.joinToString("\n", "Problems in the test pack:\n"))
    }

    private fun link(path: String, file: String, side: String, address: String, hash: String) {
        val text = """
            name = "${path.substringAfterLast('/')}"
            filename = "$file"
            side = "$side"

            [download]
            url = "$address"
            hash-format = "sha512"
            hash = "$hash"

        """.trimIndent()
        add("$path.pw.toml", text.toByteArray(), isLink = true)
    }

    private fun add(path: String, content: ByteArray, isLink: Boolean = false) {
        index.append("\n[[files]]\nfile = \"$path\"\nhash = \"${sha256(content)}\"\n")
        if (isLink) index.append("metafile = true\n")
        write(path, content)
    }

    private fun write(path: String, content: ByteArray) = pack.get().asFile.resolve(path).run {
        parentFile.mkdirs()
        writeBytes(content)
    }

    private fun sha256(content: ByteArray) = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }

    companion object {
        /** In the launcher of every player, so it must never change. */
        const val ADDRESS = "${Markdown.WEBSITE}rpt/"

        /** What people download once, by its folder in rpt. Prism takes the name of the pack from that of the file. */
        val ZIPS = mapOf("prism" to "Raureif Public Test.zip", "server" to "Raureif Public Test Server.zip")

        /** The same pack for Prism, in which each new world has the preset for an evening. */
        const val EVENING = "Raureif One Evening.zip"

        /** That preset, ready for the folder of a world. */
        const val SHORT_YEAR = "Raureif Short Year.zip"

        private val VERSION = Regex("""[1-9]\d*\.[1-9]\d*""")
        private val MODRINTH = Regex("""https://modrinth\.com/mod/([a-z0-9-]+)""")
    }
}

/** What the published pack and the tested one have in common. */
fun TestPack.fromRepository(root: Directory, project: Project) {
    mods.set(root.file("rpt/mods.txt"))
    tested.from(root.file("packtest/mods.txt"), root.file("pictures/mods.txt"))
    releases.set(readPackedReleases(root.file("rpt/raureif.txt").asFile))
    content.set(root.dir("rpt/pack"))
    page.set(root.file("website/start/rpt/index.md"))
    packVersion.set(project.providers.fileContents(root.file("rpt/version.txt")).asText.map { it.trim() })
    minecraftVersion.set(project.providers.gradleProperty("minecraft_version"))
    neoVersion.set(project.providers.gradleProperty("neo_version"))
}

/** The line of rpt/mods.txt for the program that installs and updates the pack. */
fun Project.packUpdater() = readPinnedMods(rootProject.file("rpt/mods.txt")).single { it.set == "updater" }

/** Downloads that program. It is in our zips, which its licence allows, but never in the repository. */
fun Project.packUpdaterFile(): Configuration {
    repositories.exclusiveContent {
        forRepository {
            repositories.ivy {
                name = "packwiz"
                setUrl("https://github.com/packwiz")
                patternLayout { artifact("[module]/releases/download/[revision]/[module].[ext]") }
                metadataSources { artifact() }
            }
        }
        filter { includeGroup("packwiz") }
    }
    val file = configurations.create("packUpdater") { isCanBeConsumed = false }
    packUpdater().let { dependencies.add(file.name, "packwiz:${it.project}:${it.version}@jar") }
    return file
}

/** Installs the pack as a player and as a server would do it, with the same program and from the same addresses. */
abstract class InstallTestPack @Inject constructor(
    private val pack: Provider<Directory>,
    private val updater: FileCollection,
    private val expected: PinnedMod,
    private val client: Provider<Directory>,
    private val server: Provider<Directory>,
    private val processes: ExecOperations,
) : Action<Task> {
    override fun execute(task: Task) {
        expected.check(updater.singleFile)
        for ((side, directory) in mapOf("client" to client, "server" to server)) {
            val folder = directory.get().asFile.apply { mkdirs() }
            processes.javaexec {
                classpath(updater)
                mainClass.set("link.infra.packwiz.installer.Main")
                workingDir = folder
                args("-g", "-s", side, pack.get().file("pack.toml").asFile.path)
            }
        }
    }
}
