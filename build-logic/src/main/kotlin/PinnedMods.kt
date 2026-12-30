import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import org.gradle.api.Action
import org.gradle.api.GradleException
import org.gradle.api.Task
import org.gradle.api.file.Directory
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.Provider

/**
 * Puts mods of others into the folder of a test server, if they are exactly the files that somebody has looked at before.
 *
 * @param expected by the name of the downloaded file: the name that the file really has, and its SHA-512
 */
abstract class PinnedMods @Inject constructor(
    private val gameDirectory: Provider<Directory>,
    private val downloads: FileCollection,
    private val expected: Map<String, List<String>>,
) : Action<Task> {
    override fun execute(task: Task) {
        val folder = gameDirectory.get().asFile.resolve("mods")
        folder.mkdirs()
        val files = downloads.files.associateBy { it.name }
        expected.forEach { (download, pinned) ->
            val (name, hash) = pinned
            val file = files[download] ?: throw GradleException("$name was not downloaded as $download, but there are ${files.keys}")
            if (sha512(file) != hash) {
                throw GradleException("$name is not the file that packtest/mods.txt names. Do not use it, and find out why.")
            }
            file.copyTo(folder.resolve(name))
        }
    }

    private fun sha512(file: File): String {
        val digest = MessageDigest.getInstance("SHA-512")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            generateSequence { input.read(buffer).takeIf { it > 0 } }.forEach { digest.update(buffer, 0, it) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
