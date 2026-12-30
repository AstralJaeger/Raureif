import net.neoforged.moddevgradle.internal.RunGameTask

// All Raureif mods next to real mods of others, on the server for game tests. It downloads them, so nothing here belongs to
// `build` or `runGameTestServer`. Only a Brücke is compiled against one of them, and they never get into a jar or an artifact of ours.
plugins {
    id("raureif.all-mods")
}

repositories { modrinth() }

// mods.txt has one line for each file: set, project, ID of the version, file name and SHA-512. Each set is a run of its own,
// and "world" has the machines too. A mod that switches off a part of Raureif needs a set for itself.
val pinned = readPinnedMods(file("mods.txt"))
val sets = pinned.map { it.set }.distinct().associateWith { if (it == "world") listOf("machines", "world") else listOf(it) }

@Suppress("UNCHECKED_CAST")
val raureifModIds = extra["raureifModIds"] as List<String>

@Suppress("UNCHECKED_CAST")
val bruecken = extra["bruecken"] as Map<String, String>

val packtest = tasks.register("packtest") {
    group = "verification"
    description = "Tests all Raureif mods next to real mods of others, which are downloaded for this."
}

sets.forEach { (set, parts) ->
    val wanted = pinned.filter { it.set in parts }
    val downloads = configurations.create("${set}Mods") {
        isCanBeConsumed = false
        isTransitive = false
    }
    wanted.forEach { dependencies.add(downloads.name, it.coordinates) }

    neoForge.runs.register(set) {
        type = "gameTestServer"
        gameDirectory = layout.buildDirectory.dir("gameTestRuns/$name")
        disableIdeRun()
        // A Brücke is only there together with its other mod.
        val ids = raureifModIds.filter { id -> bruecken[id]?.let { other -> wanted.any { it.project == other } } ?: true }
        loadedMods = neoForge.mods.matching { it.name in ids || it.name == "raureif_packtest" }
        systemProperty("raureif.mods", ids.joinToString(","))
        // The own tests of a Brücke too, because they already need its other mod.
        val namespaces = parts.map { "raureif_packtest_$it" } + ids.filter { it in bruecken }
        systemProperty("neoforge.enabledGameTestNamespaces", namespaces.joinToString(","))
    }
    val run = tasks.withType<RunGameTask>().named { it == "run${set.replaceFirstChar(Char::uppercase)}" }
    run.configureEach {
        inputs.files(downloads)
        // The last one that is added comes first: the directory is cleared, and then the mods get into it.
        doFirst(objects.newInstance<PinnedMods>(gameDirectory, downloads, wanted))
        doFirst(objects.newInstance<FreshGameDirectory>(gameDirectory, layout.buildDirectory))
    }
    packtest.configure { dependsOn(run) }
}
// Two servers at once would need twice the memory.
sets.keys.map { "run${it.replaceFirstChar(Char::uppercase)}" }.zipWithNext().forEach { (first, second) ->
    tasks.withType<RunGameTask>().named { it == second }.configureEach { mustRunAfter(first) }
}
