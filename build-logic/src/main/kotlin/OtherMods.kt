import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import org.gradle.api.Action
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.artifacts.dsl.RepositoryHandler
import org.gradle.api.file.ArchiveOperations
import org.gradle.api.file.FileCollection
import org.gradle.kotlin.dsl.newInstance

/** A line of packtest/mods.txt, pictures/mods.txt or rpt/mods.txt: exactly one file of somebody else that we have looked at. */
data class PinnedMod(val set: String, val project: String, val version: String, val file: String, val hash: String) : java.io.Serializable {
    private val type get() = file.substringAfterLast('.')
    val isShaderPack get() = type == "zip"
    val coordinates get() = "maven.modrinth:$project:$version@$type"

    /** As Modrinth calls it. */
    val download get() = "$project-$version.$type"

    val address get() = "https://api.modrinth.com/maven/maven/modrinth/$project/$version/$download"

    fun check(file: File) {
        val digest = MessageDigest.getInstance("SHA-512")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            generateSequence { input.read(buffer).takeIf { it > 0 } }.forEach { digest.update(buffer, 0, it) }
        }
        if (digest.digest().joinToString("") { "%02x".format(it) } != hash) {
            throw GradleException("$file is not the file that mods.txt names. Do not use it, and find out why.")
        }
    }
}

fun readPinnedMods(list: File) = list.readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map {
    val parts = it.trim().split(Regex("\\s+"))
    require(parts.size == 5) { "Wrong line in $list: $it" }
    PinnedMod(parts[0], parts[1], parts[2], parts[3], parts[4])
}

/** Only for mods of others, and only they come from there. */
fun RepositoryHandler.modrinth() = exclusiveContent {
    forRepository { maven { name = "Modrinth"; setUrl("https://api.modrinth.com/maven") } }
    filter { includeGroup("maven.modrinth") }
}

/** Stops a task if a downloaded mod is not the file that it should be. */
abstract class CheckPinnedMods @Inject constructor(
    private val downloads: FileCollection,
    private val expected: List<PinnedMod>,
) : Action<Task> {
    override fun execute(task: Task) = expected.forEach { pinned ->
        pinned.check(downloads.files.single { it.name == pinned.download })
    }
}

abstract class Archives @Inject constructor(val operations: ArchiveOperations)

/** The jars that mods have inside of their own. Not in the script itself, because Gradle could not remember it then. */
fun Project.librariesInside(mods: FileCollection): FileCollection {
    val archives = objects.newInstance<Archives>().operations
    return files(mods.elements.map { jars -> jars.map { archives.zipTree(it).matching { include("META-INF/jarjar/*.jar") } } })
}
