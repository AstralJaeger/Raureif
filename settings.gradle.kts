pluginManagement {
    includeBuild("build-logic")
}

rootProject.name = "raureif"

// A mod is included once work on it starts, so the repository never shows empty mods.
include("bom")
include("dunst")
include("glut")
include("hitze")
include("kern")
include("strom")
include("warte")
include("wasser")
include("wege")
include("weite")
include("wetter")
include("zeit")
include("together")
include("packtest")
include("benchmark")
include("pictures")

// A Brücke can only be built with the file of another mod, which is downloaded. If that is gone, -PwithoutBruecken builds all
// others. The project is called as in the tag of a release, such as bruecke-create.
if (!providers.gradleProperty("withoutBruecken").isPresent) {
    listOf("cold-sweat", "create", "kubejs").forEach {
        include("bruecke-$it")
        project(":bruecke-$it").projectDir = file("bruecken/$it")
    }
}
