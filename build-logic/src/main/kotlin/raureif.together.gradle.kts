import java.util.Properties
import net.neoforged.moddevgradle.internal.RunGameTask

// All mods of the repository in one game, with their tests. It is not a mod that anybody gets, so there is no jar.
plugins {
    java
    id("net.neoforged.moddev")
}

java.toolchain.languageVersion = JavaLanguageVersion.of(21)

val testModId = "raureif_together"
val raureifMods = rootProject.subprojects.mapNotNull { mod ->
    val file = mod.projectDir.resolve("gradle.properties")
    val values = Properties().apply { if (file.exists()) file.inputStream().use(::load) }
    values.getProperty("mod_id")?.let { mod to it }
}
raureifMods.forEach { (mod) -> evaluationDependsOn(mod.path) }

neoForge {
    version = providers.gradleProperty("neo_version").get()
    runs {
        register("gameTestServer") {
            type = "gameTestServer"
            // Those of each mod as well: they must also pass while all others are installed.
            systemProperty("neoforge.enabledGameTestNamespaces", (raureifMods.map { it.second } + testModId).joinToString(","))
            gameDirectory = layout.buildDirectory.dir("gameTestRuns/$name")
            // An IDE would start the game without Gradle, and so without a fresh directory.
            disableIdeRun()
            // Tests in a random order and at random dates: -PtestSeed=random, or the number that such a run has logged.
            providers.gradleProperty("testSeed").orNull?.let { systemProperty("raureif.testSeed", it) }
        }
        register("client") { client() }
        configureEach {
            // The mods that must be there, so that the run cannot pass without them.
            systemProperty("raureif.mods", raureifMods.joinToString(",") { it.second })
            // For the tests that compare files such as the presets with the mods. A client loads them too.
            systemProperty("raureif.repository", rootDir.path)
        }
    }
    mods {
        raureifMods.forEach { (mod, id) ->
            register(id) {
                val sources = mod.extensions.getByType<SourceSetContainer>()
                listOf("main", "domain", "api", "gametest").forEach { sourceSet(sources[it]) }
            }
        }
        register(testModId) { sourceSet(sourceSets.main.get()) }
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-Xlint:all,-processing,-classfile,-serial,-this-escape")
}
tasks.withType<RunGameTask>().named { it.startsWith("runGameTestServer") }.configureEach {
    doFirst(objects.newInstance<FreshGameDirectory>(gameDirectory, layout.buildDirectory))
}
tasks.named { it.startsWith("createGameTestServer") && it.endsWith("LaunchScript") }.configureEach { enabled = false }
tasks.jar { enabled = false }
