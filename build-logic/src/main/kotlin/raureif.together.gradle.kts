// The tests of all mods once more, with all of them in one game, and those that need several.
plugins {
    id("raureif.all-mods")
}

@Suppress("UNCHECKED_CAST")
val raureifModIds = extra["raureifModIds"] as List<String>

neoForge.runs {
    register("gameTestServer") {
        type = "gameTestServer"
        // Those of each mod as well: they must also pass while all others are installed.
        systemProperty("neoforge.enabledGameTestNamespaces", (raureifModIds + "raureif_together").joinToString(","))
        gameDirectory = layout.buildDirectory.dir("gameTestRuns/$name")
        // An IDE would start the game without Gradle, and so without a fresh directory.
        disableIdeRun()
        // Tests in a random order and at random dates: -PtestSeed=random, or the number that such a run has logged.
        providers.gradleProperty("testSeed").orNull?.let { systemProperty("raureif.testSeed", it) }
    }
    register("client") { client() }
}
