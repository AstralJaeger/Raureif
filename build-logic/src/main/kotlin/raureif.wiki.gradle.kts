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

// What website/build.sh and website.yml publish. Both are a part of the check, so that a page that cannot be published is found early.
tasks.withType<PublishedPages>().configureEach {
    group = "documentation"
    repository = layout.projectDirectory
}
val websitePages = tasks.register<WebsitePages>("websitePages") {
    description = "Makes the source of the website from wiki/guide and wiki/packs."
    address = providers.gradleProperty("websiteAddress").orElse(Markdown.WEBSITE)
    pages = layout.buildDirectory.dir("website/docs")
}
val developerWiki = tasks.register<DeveloperWikiPages>("developerWiki") {
    description = "Makes the pages of the GitHub wiki from wiki/dev and wiki/api."
    pages = layout.buildDirectory.dir("developer-wiki")
}
tasks.register<WebsitePictures>("websitePictures") {
    group = "documentation"
    description = "Downloads the pictures of the game for the website."
    list = layout.projectDirectory.file("website/pictures.txt")
    pictures = layout.buildDirectory.dir("website/pictures")
}

tasks.register("check") { dependsOn(checkWiki, websitePages, developerWiki) }
tasks.register("build") { dependsOn("check") }
