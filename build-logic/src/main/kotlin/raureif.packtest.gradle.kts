import net.neoforged.moddevgradle.internal.RunGameTask

// All Raureif mods next to real mods of others, on the server for game tests. It downloads them, so nothing here belongs to
// `build` or `runGameTestServer`. They are never compiled against, and never get into a jar or an artifact of ours.
plugins {
    id("raureif.all-mods")
}

repositories {
    exclusiveContent {
        forRepository {
            maven("https://api.modrinth.com/maven") { name = "Modrinth" }
        }
        filter { includeGroup("maven.modrinth") }
    }
}

// mods.txt has one line for each file: set, project, ID of the version, file name and SHA-512.
val pinned = file("mods.txt").readLines()
    .filter { it.isNotBlank() && !it.startsWith("#") }
    .map { it.trim().split(Regex("\\s+")) }
val sets = mapOf("machines" to listOf("machines"), "world" to listOf("machines", "world"))
pinned.forEach { require(it.size == 5 && it[0] in sets) { "Wrong line in mods.txt: $it" } }

val packtest = tasks.register("packtest") {
    group = "verification"
    description = "Tests all Raureif mods next to real mods of others, which are downloaded for this."
}

sets.forEach { (set, parts) ->
    val wanted = pinned.filter { it[0] in parts }
    val downloads = configurations.create("${set}Mods") {
        isCanBeConsumed = false
        isTransitive = false
    }
    wanted.forEach { (_, project, version) -> dependencies.add(downloads.name, "maven.modrinth:$project:$version") }

    neoForge.runs.register(set) {
        type = "gameTestServer"
        systemProperty("neoforge.enabledGameTestNamespaces", parts.joinToString(",") { "raureif_packtest_$it" })
        gameDirectory = layout.buildDirectory.dir("gameTestRuns/$name")
        disableIdeRun()
    }
    val run = tasks.withType<RunGameTask>().named { it == "run${set.replaceFirstChar(Char::uppercase)}" }
    run.configureEach {
        inputs.files(downloads)
        // The last one that is added comes first: the directory is cleared, and then the mods get into it.
        doFirst(objects.newInstance<PinnedMods>(gameDirectory, downloads, wanted.associate { "${it[1]}-${it[2]}.jar" to it.drop(3) }))
        doFirst(objects.newInstance<FreshGameDirectory>(gameDirectory, layout.buildDirectory))
    }
    packtest.configure { dependsOn(run) }
}
// Two servers at once would need twice the memory.
tasks.withType<RunGameTask>().named { it == "runWorld" }.configureEach { mustRunAfter("runMachines") }
