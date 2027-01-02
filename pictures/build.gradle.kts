import net.neoforged.moddevgradle.internal.RunGameTask

// Pictures of the real game, made on GitHub. Like the run with all mods, this is not a mod that anybody gets: it has no version and
// no jar. Do not start it on a computer that somebody uses, because it opens the game and closes it again by itself.
plugins {
    id("raureif.all-mods")
}

repositories {
    mavenCentral()
    modrinth()
}

// -Pmods=sodium takes the pictures with Sodium, -Pmods=photon with Sodium, Iris and that shader pack, and -Pmods=create with Create and
// our Brücke for it. See mods.txt.
val mods = providers.gradleProperty("mods").getOrElse("")
val pinned = readPinnedMods(file("mods.txt")).filter { it.set == mods || hasShaders(mods) && it.set in listOf("sodium", "iris") }
require(mods.isEmpty() || pinned.any { it.set == mods }) { "pictures/mods.txt has no $mods" }
if (mods == "create") {
    require(findProject(":bruecke-create") != null) { "Pictures with Create need its Brücke, so leave out -PwithoutBruecken" }
    val tested = readPinnedMods(rootProject.file("packtest/mods.txt")).map { it.hash }
    require(pinned.all { it.hash in tested }) { "pictures/mods.txt has another Create than packtest/mods.txt" }
}
val downloads = configurations.create("otherMods") {
    isCanBeConsumed = false
    isTransitive = false
}

fun hasShaders(set: String) = set !in listOf("", "sodium", "iris", "create")

dependencies {
    compileOnly(project(":kern", configuration = "apiOnly"))
    listOf("dunst", "warte", "wege", "wetter").forEach {
        compileOnly(rootProject.project(":$it").extensions.getByType<SourceSetContainer>()["scene"].output)
    }
    pinned.forEach { downloads(it.coordinates) }
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

neoForge.runs {
    // Not called "client", so that `runClient` for all mods does not start it.
    register("pictures") {
        client()
        gameDirectory = layout.buildDirectory.dir(if (mods.isEmpty()) "game" else "game-$mods")
        programArguments.addAll("--width", "1280", "--height", "720")
        jvmArgument("-Xmx4G")
        // -Pscenes=bridge,wall only takes those. -Pscout also takes the second best views, to choose from.
        systemProperty("raureif.pictures.scenes", providers.gradleProperty("scenes").getOrElse(""))
        systemProperty("raureif.pictures.scout", hasProperty("scout").toString())
        // Colours are different with shaders, so checks only say what they have measured.
        systemProperty("raureif.pictures.shaders", hasShaders(mods).toString())
        disableIdeRun()
    }
}

tasks.withType<RunGameTask>().configureEach {
    // The last one that is added runs first.
    if (mods.isNotEmpty()) {
        inputs.files(downloads)
        pinned.filter { it.isShaderPack }.forEach {
            doFirst(objects.newInstance<ShaderSettings>(gameDirectory, it.file, file("shaders/$mods.txt")))
        }
        doFirst(objects.newInstance<PinnedMods>(gameDirectory, downloads, pinned))
    }
    doFirst(objects.newInstance<GameFiles>(layout.projectDirectory.dir("game"), gameDirectory))
    doFirst(objects.newInstance<FreshGameDirectory>(gameDirectory, layout.buildDirectory))
}

// The title of the README: three slices with a shader pack, and the blizzard without it. See wiki/dev/taking-pictures.md.
tasks.register<JavaExec>("mixedTitle") {
    description = "Puts the title picture together from two runs. Does not start the game."
    classpath = sourceSets.main.get().output
    mainClass = "io.github.astraljaeger.raureif.pictures.MixedTitle"
    fun picture(game: String, name: String) = layout.buildDirectory.file("$game/pictures/pictures/forest-village-$name.png").get().asFile.path
    args(layout.buildDirectory.dir("title").get().asFile.path)
    args(listOf("summer", "frost", "snow").map { picture("game-photon", it) } + picture("game", "blizzard"))
}

tasks.test { useJUnitPlatform() }
