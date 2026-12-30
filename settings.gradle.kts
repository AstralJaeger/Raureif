pluginManagement {
    includeBuild("build-logic")
}

rootProject.name = "raureif"

// A mod is included once work on it starts, so the repository never shows empty mods.
include("bom")
include("dunst")
include("hitze")
include("kern")
include("wasser")
include("weite")
include("wetter")
include("zeit")
include("together")
include("packtest")
