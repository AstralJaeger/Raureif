import java.io.File

/** The pictures of menus on the pages for players. They are in a pre-release and not in the repository, as all pictures of the game. */
class GamePictures(list: File) {
    private val lines = list.readLines().filter { it.isNotBlank() && !it.startsWith("#") }

    /** Name of the pre-release. */
    val tag = lines.first()

    private val entries = lines.drop(1).associate { line -> line.trim().split(Regex("\\s+")).let { (hash, name) -> name to hash } }

    /** SHA-256 of each picture by its name. */
    val hashes = entries.filterValues { it != MISSING }

    /** Those that the next pre-release will have. Only main can publish it, so a new recipe has to be there before its picture. */
    val missing = entries.keys - hashes.keys

    /** The same text with pictures from the pre-release in the list. */
    fun update(text: String) = LINK.replace(text) { "![${it.groupValues[1]}](${address(it.groupValues[3])})" }

    fun address(name: String) = "$DOWNLOADS$tag/$name"

    companion object {
        /** What the scenes "recipes" and "create-recipes" make of each recipe of our mods, by its file. As in RecipeScenes.java. */
        fun ofRecipes(root: File): Map<File, String> = listOf(root, root.resolve("bruecken"))
            .flatMap { it.listFiles().orEmpty().toList() }
            .flatMap { it.resolve("src/main/resources/data").listFiles().orEmpty().toList() }
            .filter { it.name.startsWith(OURS) }
            .flatMap { data ->
                val folder = data.resolve("recipe")
                folder.walk().filter { it.extension == "json" }.map { file ->
                    val path = file.relativeTo(folder).invariantSeparatorsPath.removeSuffix(".json")
                    file to "recipe-${data.name.removePrefix(OURS)}-$path.png".replace('_', '-')
                }
            }
            .toMap()

        private const val OURS = "raureif_"
        private const val MISSING = "missing"
        const val LIST = "website/pictures.txt"
        private const val DOWNLOADS = "${Markdown.REPOSITORY}/releases/download/"

        /** Its text for those who cannot see it, the tag and the name. */
        val LINK = Regex("""!\[([^]]*)]\(${Regex.escape(DOWNLOADS)}(pictures-\d+)/([^)\s]+\.png)\)""")
    }
}
