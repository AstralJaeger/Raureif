import java.util.Properties

// The texts of the repository. The root project has no clean task on purpose, because its build folder belongs to nobody.
fun values(file: File) = Properties().apply { if (file.exists()) file.inputStream().use(::load) }

// From the folders, so that the Brücken are also there with -PwithoutBruecken.
val modVersions = listOf(rootDir, file("bruecken")).flatMap { it.listFiles().orEmpty().sorted() }
    .map { values(it.resolve("gradle.properties")) }
    .filter { it.containsKey("mod_id") }
    .associate { it.getProperty("mod_name") to it.getProperty("mod_version") }

tasks.withType<WikiTask>().configureEach {
    group = "documentation"
    repository = layout.projectDirectory
    mods = modVersions
    minecraftVersion = providers.gradleProperty("minecraft_version")
    neoVersion = providers.gradleProperty("neo_version")
}
val checkWiki = tasks.register<WikiTask>("checkWiki") {
    description = "Checks the links, anchors and versions in the wiki and the other texts."
    write = false
}
tasks.register<WikiTask>("updateWiki") {
    description = "Writes the current versions into all pages of the wiki, then checks them."
    write = true
}
tasks.register("check") { dependsOn(checkWiki) }
tasks.register("build") { dependsOn("check") }
