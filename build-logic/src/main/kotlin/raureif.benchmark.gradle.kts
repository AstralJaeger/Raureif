import net.neoforged.moddevgradle.internal.RunGameTask

// Measures how much time all Raureif mods take on a server, see wiki/dev/measuring-speed.md. It takes long and needs a quiet computer, so
// `build` only compiles it, and nothing runs it but its own tasks.
plugins {
    id("raureif.all-mods")
}

repositories { modrinth() }

// The agent is a part of the Java virtual machine and not of the game, so it has a source set and jars of its own.
val agent = sourceSets.create("agent")
val internalAsm = "java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED"
tasks.named<JavaCompile>(agent.compileJavaTaskName) {
    options.compilerArgs.addAll(listOf("--add-exports", internalAsm))
}
dependencies { compileOnly(agent.output) }

// Only for the devices, which are only there together with Kern.
dependencies { compileOnly(project(":kern", configuration = "apiOnly")) }

// Classes of the game and of the mods can only see the counters if the virtual machine itself loads them.
val counters = "**/benchmark/agent/Probe.class"
val probeJar = tasks.register<Jar>("probeJar") {
    from(agent.output) { include(counters) }
    archiveFileName = "probe.jar"
    destinationDirectory = layout.buildDirectory.dir("agent")
}
val agentJar = tasks.register<Jar>("agentJar") {
    from(agent.output) { exclude(counters) }
    archiveFileName = "agent.jar"
    destinationDirectory = layout.buildDirectory.dir("agent")
    manifest.attributes(
        "Premain-Class" to "io.github.astraljaeger.raureif.benchmark.agent.ProbeAgent",
        "Boot-Class-Path" to "probe.jar",
        "Can-Retransform-Classes" to "true",
    )
}

// Next to the same mods as packtest, except for those that switch off a part of Raureif.
val pinned = readPinnedMods(rootProject.file("packtest/mods.txt")).filter { it.set in listOf("machines", "world") }
val downloads = configurations.create("otherMods") {
    isCanBeConsumed = false
    isTransitive = false
}
pinned.forEach { dependencies.add(downloads.name, it.coordinates) }

@Suppress("UNCHECKED_CAST")
val raureifModIds = extra["raureifModIds"] as List<String>

@Suppress("UNCHECKED_CAST")
val bruecken = extra["bruecken"] as Map<String, String>

fun setting(name: String) = providers.gradleProperty(name).getOrElse("")

val groups = mapOf("benchmark" to listOf("plain", "suite"), "benchmarkWithMods" to listOf("plainWithMods", "suiteWithMods"))
groups.forEach { (task, names) ->
    names.forEach { set ->
        val hasOthers = set.endsWith("WithMods")
        neoForge.runs.register(set) {
            type = "gameTestServer"
            gameDirectory = layout.buildDirectory.dir("gameTestRuns/$name")
            disableIdeRun()
            val ids = raureifModIds.filter { id -> bruecken[id]?.let { other -> hasOthers && pinned.any { it.project == other } } ?: true }
            loadedMods = neoForge.mods.matching {
                it.name == "raureif_benchmark" || set.startsWith("suite") && it.name in ids
            }
            systemProperty("neoforge.enabledGameTestNamespaces", "raureif_benchmark")
            systemProperty("benchmark.scenarios", setting("scenarios"))
            systemProperty("benchmark.settle", setting("settle"))
            systemProperty("benchmark.minutes", setting("minutes"))
            systemProperty("benchmark.repeat", setting("repeat"))
            systemProperty("benchmark.report", layout.buildDirectory.file("benchmark/$set.md").get().asFile.path)
            jvmArguments.addAll("-Xms5G", "-Xmx5G", "--add-exports=$internalAsm")
            jvmArguments.add(agentJar.flatMap { it.archiveFile }.map { "-javaagent:${it.asFile}" })
        }
        tasks.withType<RunGameTask>().named { it == "run${set.replaceFirstChar(Char::uppercase)}" }.configureEach {
            dependsOn(probeJar, agentJar)
            if (hasOthers) {
                inputs.files(downloads)
                doFirst(objects.newInstance<PinnedMods>(gameDirectory, downloads, pinned))
            }
            doFirst(objects.newInstance<SameWorldSize>(gameDirectory))
            doFirst(objects.newInstance<FreshGameDirectory>(gameDirectory, layout.buildDirectory))
        }
    }
    tasks.register(task) {
        group = "verification"
        description = "Measures the time per tick of all Raureif mods, and of the same world without them. Takes long."
        dependsOn(names.map { "run${it.replaceFirstChar(Char::uppercase)}" })
    }
}
// Never two at once, or they would measure each other.
groups.values.flatten().map { "run${it.replaceFirstChar(Char::uppercase)}" }.zipWithNext().forEach { (first, second) ->
    tasks.withType<RunGameTask>().named { it == second }.configureEach { mustRunAfter(first) }
}
