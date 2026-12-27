# Raureif

Small NeoForge mods that make the environment matter in large modpacks. The name is German for hoarfrost.

| Mod | Purpose | Status |
| --- | --- | --- |
| Raureif: Kern | Calendar and local climate, used by all other mods | In development |

Wetter (seasons and weather) and Hitze (heat, cold and climate gear) come next. Target: Minecraft 1.21.1 on NeoForge.

Install the mods on both the server and every client. A client with Kern can only join servers that have it too.

## For players

The season and day are shown at the top left of the screen, in every dimension. To hide or move the line, open Mods in the pause menu, select Raureif: Kern and click Config. You can also edit `config/raureif_kern-client.toml`:

| Setting | Meaning | Default |
| --- | --- | --- |
| `hud.showSeason` | Shows the season and day | `true` |
| `hud.position` | `TOP_LEFT`, `TOP_RIGHT` (below the effect icons) or `BOTTOM_LEFT` (below the chat) | `TOP_LEFT` |

In a narrow window, `BOTTOM_LEFT` has no room next to the hearts, so the line moves to the top left. A long scoreboard, several boss bars or a long boss name can cover the line at the top.

### Other season mods

Only one season mod can run at a time. If one of these is installed too, all Raureif mods switch themselves off:

- Serene Seasons (`sereneseasons`)
- Homeostatic Seasons (`homeostaticseasons`)
- Ecliptic Seasons (`eclipticseasons`)

The game still starts, but Raureif has no effect, and a warning asks you to uninstall one of the two. Players see it before the main menu, unless NeoForge's load warnings are turned off. Operators and the owner of a singleplayer world also see it in the chat when they join. Servers write it to the log. Any player can run `/raureif` to see the reason.

Your worlds stay safe. Once the other mod is gone, the calendar continues from the date where it stopped. On a server, only the mods installed there count.

Raureif does not recognise any other season mod and would run alongside it, so you would have two kinds of seasons at once. If you find one, please [report it](https://github.com/AstralJaeger/Raureif/issues).

## Use the API

The BOM keeps the versions of all Raureif artifacts aligned:

```kotlin
dependencies {
    compileOnly(platform("io.github.astraljaeger.raureif:raureif-bom:<version>"))
    compileOnly("io.github.astraljaeger.raureif:raureif_kern-api")
}
```

Alphas are on [GitHub Packages](https://github.com/AstralJaeger/Raureif/packages), which needs a GitHub token. Betas and releases go to Maven Central.

```java
if (ModList.get().isLoaded("raureif_kern")) {
    float celsius = ClimateApi.get().temperature(level, pos);
}
```

Keep code that uses the API in its own class, so your mod still loads without Raureif.

Raureif is switched off next to [another season mod](#other-season-mods). All methods can still be called then: the temperature is always 15 °C and `season` returns null. If your mod adds something to Raureif, check this on the server before anything it does there:

```java
if (!ClimateApi.get().isActive()) {
    return;
}
```

Client code does not need the check. It should only show what the server sends, because the server can have other mods than the client.

## For pack makers

### Heat sources

| Block tag | Meaning | Default |
| --- | --- | --- |
| `raureif_kern:heat_sources` | Blocks that warm their surroundings | Campfires, furnace, blast furnace, smoker, fire, lava, magma block |

A block with a `lit` state only gives heat while it is lit. All other blocks in the tag always give heat, including machines that show their activity in another way. To add blocks, put a file at `data/raureif_kern/tags/block/heat_sources.json` in a datapack:

```json
{
  "values": ["minecraft:lava_cauldron"]
}
```

### Biome temperature

Every biome uses its vanilla temperature, so biomes from other mods work without setup. To change one, put a file at `data/raureif_kern/data_maps/worldgen/biome/climate.json` in a datapack:

```json
{
  "values": {
    "#minecraft:is_savanna": { "temperature": 30 },
    "minecraft:plains": { "temperature": 18 }
  }
}
```

- `temperature` is in °C, from -100 to 100. It is the temperature on a spring day at y = 80 or below. Altitude changes it everywhere, season and night only in dimensions with seasons, such as the Overworld.
- Keys are biomes or biome tags. If several entries match a biome, the last one counts, so put tags first. Packs that load later override earlier ones.
- `/reload` applies changes. If a value is invalid, the log shows an error and the whole file is skipped. A misspelled biome logs an error and only skips that entry. A misspelled tag is ignored without a message.
- To check a value, stand in the biome at y = 80 or below, away from its border, and run `/raureif season set spring 3`, `/time set noon` and `/raureif climate`. The first two days of a season still mix in the previous one. The commands need operator rights or cheats, and the first one changes the calendar of the world.
- Only Raureif uses this value. Where vanilla rain falls as snow does not change.

### Server settings

The settings are in `config/raureif_kern-server.toml`. The game creates the file when a world is loaded for the first time. In singleplayer, you can also change them in the game, next to the player settings, unless the world is open to LAN.

To use other values in a single world, put a copy of the file into the `serverconfig` folder of that world. Then load the world again, or restart the server. From then on, only the copy counts for that world.

| Setting | Meaning | Default |
| --- | --- | --- |
| `calendar.seasonLengthDays` | Days per season, from 1 to 1000. Changing this in an existing world also changes its current date. | `12` |
| `calendar.pauseWhenEmpty` | The calendar stops while no player is online. | `true` |
| `climate.altitudeCooling` | It gets 1 °C colder per 16 blocks above y = 80. Turn it off for skyblock worlds. | `true` |

## Build

You need a Java 21 JDK.

```sh
./gradlew build                     # all mods and unit tests
./gradlew runGameTestServer         # tests inside the game
./gradlew :kern:runClient           # start the game
```

## License

[Apache 2.0](LICENSE)
