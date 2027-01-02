import java.util.Properties
import net.neoforged.moddevgradle.internal.RunGameTask

// All mods of the repository in one game, with their tests. It is not a mod that anybody gets, so there is no jar.
plugins {
    java
    id("net.neoforged.moddev")
}

java.toolchain.languageVersion = JavaLanguageVersion.of(21)

val raureifMods = rootProject.subprojects.mapNotNull { mod ->
    val file = mod.projectDir.resolve("gradle.properties")
    val values = Properties().apply { if (file.exists()) file.inputStream().use(::load) }
    // A Brücke only starts next to the other mod. For pictures, -Pmods names the one that is there.
    val otherMod = values.getProperty("other_mod")
    val isThere = otherMod == null || hasProperty("with_bruecken") || hasProperty("with_scenes") && otherMod == findProperty("mods")
    values.getProperty("mod_id")?.takeIf { isThere }?.let { Triple(mod, it, otherMod) }
}
raureifMods.forEach { (mod) -> evaluationDependsOn(mod.path) }
// For the scripts that build on this one.
extra["raureifModIds"] = raureifMods.map { it.second }
// The other mod by the ID of each Brücke, as packtest/mods.txt calls it.
extra["bruecken"] = raureifMods.filter { it.third != null }.associate { it.second to it.third }

neoForge {
    version = providers.gradleProperty("neo_version").get()
    runs.configureEach {
        // The mods that must be there, so that the run cannot pass without them.
        systemProperty("raureif.mods", raureifMods.joinToString(",") { it.second })
        // For the tests that compare files such as the presets with the mods. A client loads them too.
        systemProperty("raureif.repository", rootDir.path)
    }
    mods {
        raureifMods.forEach { (mod, id) ->
            register(id) {
                val sources = mod.extensions.getByType<SourceSetContainer>()
                listOfNotNull(
                    "main", "domain", "api",
                    "gametest".takeUnless { hasProperty("without_tests") },
                    "scene".takeIf { hasProperty("with_scenes") && it in sources.names },
                ).forEach { sourceSet(sources[it]) }
            }
        }
        register("raureif_${project.name}") { sourceSet(sourceSets.main.get()) }
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-Xlint:all,-processing,-classfile,-serial,-this-escape")
}
tasks.withType<RunGameTask>().named { it.startsWith("runGameTestServer") }.configureEach {
    doFirst(objects.newInstance<FreshGameDirectory>(gameDirectory, layout.buildDirectory))
}
tasks.named { it.startsWith("create") && it.endsWith("LaunchScript") && !it.contains("Client") }.configureEach { enabled = false }
tasks.jar { enabled = false }
