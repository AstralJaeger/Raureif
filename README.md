# Raureif

Small NeoForge mods that make the environment matter in large modpacks. The name is German for hoarfrost.

| Mod | Purpose | Status |
| --- | --- | --- |
| Raureif: Kern | Calendar and local climate, used by all other mods | In development |
| Raureif: Wetter | Crops and trees that follow the seasons. Weather comes later. Needs Kern. | In development |

Hitze (heat, cold and climate gear) comes next. Target: Minecraft 1.21.1 on NeoForge.

Install the mods on both the server and every client. A client with Kern can only join servers that have it too.

## For players

The season and day are shown at the top left of the screen, in every dimension. To hide or move the line, open Mods in the pause menu, select Raureif: Kern and click Config. You can also edit `config/raureif_kern-client.toml`:

| Setting | Meaning | Default |
| --- | --- | --- |
| `hud.showSeason` | Shows the season and day | `true` |
| `hud.position` | `TOP_LEFT`, `TOP_RIGHT` (below the effect icons) or `BOTTOM_LEFT` (below the chat) | `TOP_LEFT` |

In a narrow window, `BOTTOM_LEFT` has no room next to the hearts, so the line moves to the top left. A long scoreboard, several boss bars or a long boss name can cover the line at the top.

### Farming with Wetter

Crops take three times as long as in vanilla, and the season changes their speed:

| Season | Speed | Wheat in rows takes | Wheat in a solid field takes |
| --- | --- | --- | --- |
| Spring | 1.2× | 60 minutes | 2 hours |
| Summer | 1.0× | 72 minutes | 2 hours 25 minutes |
| Fall | 0.8× | 90 minutes | 3 hours |
| Winter | 0 | Does not grow | Does not grow |

These are averages for wheat on wet farmland. A season lasts 12 days, which is 4 hours.

- **Plant in rows.** Leave every other row empty, or plant a different crop there. As in vanilla, a crop with the same crop on all sides grows only half as fast.
- **In winter, build a greenhouse.** Any roof keeps crops growing at half speed, and glass lets the light in. With a heat source within 8 blocks, such as a lit campfire, they grow at summer speed. Heat without a roof does not help. Water counts as a roof too, so kelp in deeper water keeps growing.
- **In the other seasons,** a roof or a heat source makes no difference.
- **In dimensions without seasons,** such as the Nether and the End, it is always summer for crops and saplings.
- **Not only food:** sugar cane, cactus, bamboo, cocoa, berries, nether wart, kelp, chorus and most vines slow down in the same way.
- **Not affected:** pitcher plants (except for bone meal in winter, see below), mushrooms, normal vines, bamboo shoots until they become a stalk, propagules that still hang on a mangrove, and grass.
- **Other mods:** their crops and saplings follow the seasons if they grow like vanilla ones. Machines that grow plants on their own keep their full speed.

**Trees** also take longer, but keep growing in winter:

| Season | Speed | Single sapling takes | Four saplings for a large tree take |
| --- | --- | --- | --- |
| Without Raureif | | 16 minutes | 6 minutes |
| Spring | 1.2× | 40 minutes | 14 minutes |
| Summer | 1.0× | 48 minutes | 16 minutes |
| Fall | 0.8× | 1 hour | 20 minutes |
| Winter | 0.25× | 3 hours 10 minutes | 53 minutes |

- These are averages, and only time with enough light counts. As in vanilla, most saplings pause at night unless a torch or another light is close.
- A roof or a heat source makes no difference for saplings.

**Bone meal** works as in vanilla, with one exception: in winter, crops without a roof refuse it. You keep the bone meal, and a line above the hotbar tells you why. Dispensers and villagers keep theirs too. Any roof is enough, without a heat source. Saplings, grass, flowers, moss, mushrooms, kelp and bamboo accept bone meal all year.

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

### Crop and sapling growth

Every plant that uses NeoForge's `CropGrowEvent` follows the seasons, so most crops from other mods work without setup. So does every sapling that extends the vanilla sapling or is in the block tag `#minecraft:saplings`, if it uses NeoForge's `BlockGrowFeatureEvent`. To change a plant, put a file at `data/raureif_wetter/data_maps/block/crop_growth.json` in a datapack:

```json
{
  "values": {
    "minecraft:potatoes": { "winter": 0.3 },
    "minecraft:spruce_sapling": { "winter": 0.8 },
    "minecraft:cactus": { "spring": 100, "summer": 100, "fall": 100, "winter": 100 }
  }
}
```

- `spring`, `summer`, `fall` and `winter` are speeds from 0 to 100, for crops under the open sky and for saplings anywhere. A season you leave out keeps its usual speed: 1.2, 1.0, 0.8, and in winter 0 for crops or 0.25 for saplings.
- 1 is the normal speed in summer, which is a third of vanilla speed. 100 is always vanilla speed, so the cactus above is not affected by Wetter at all. Nothing can grow faster than in vanilla.
- In winter, a roof raises the speed of a crop to at least 0.5, and a roof with a heat source to at least 1.0. In the other seasons, and for saplings, they change nothing. For cactus, chorus, kelp and vines, both are measured from the block above the plant, or below it for vines that hang down.
- `summer` also counts in dimensions without seasons.
- Keys are blocks or block tags, such as `#minecraft:crops`. If several entries match a block, only the last one counts, so put tags first. Packs that load later override earlier ones.
- `/reload` applies changes. If a value is invalid, the log shows an error and the whole file is skipped.
- If another mod forces a crop to grow or not to grow through the same event, that decision stays.

### Bone meal in winter

| Block tag | Meaning | Default |
| --- | --- | --- |
| `raureif_wetter:crops` | Crops that refuse bone meal in winter without a roof | `#minecraft:bee_growables` (all vanilla crops, sweet berries and glow berries), cocoa |

Blocks that extend the vanilla crop class count as well, even if they are not in the tag. To add others, put a file at `data/raureif_wetter/tags/block/crops.json` in a datapack.

A crop only refuses bone meal if its `winter` speed is 0. So the potatoes in the example above accept it all year. Glow berries consist of two blocks, `minecraft:cave_vines` and `minecraft:cave_vines_plant`, which need an entry each.

The tag has no influence on how fast a plant grows. Fertilisers from other mods follow the rule if they fire NeoForge's `BonemealEvent`, as bone meal does. Bees are not affected.

### Server settings

The settings are in `config/raureif_kern-server.toml` and `config/raureif_wetter-server.toml`. The game creates the files when a world is loaded for the first time. In singleplayer, you can also change them in the game: open Mods in the pause menu, select the mod and click Config. This is not possible while the world is open to LAN.

To use other values in a single world, put a copy of the file into the `serverconfig` folder of that world. Then load the world again, or restart the server. From then on, only the copy counts for that world.

| Setting | Meaning | Default |
| --- | --- | --- |
| `calendar.seasonLengthDays` | Days per season, from 1 to 1000. Changing this in an existing world also changes its current date. | `12` |
| `calendar.pauseWhenEmpty` | The calendar stops while no player is online. | `true` |
| `climate.altitudeCooling` | It gets 1 °C colder per 16 blocks above y = 80. Turn it off for skyblock worlds. | `true` |

Wetter has these:

| Setting | Meaning | Default |
| --- | --- | --- |
| `growth.enabled` | Crops, saplings and bone meal follow the seasons. **Turn it off to restore vanilla growth**, also in winter. | `true` |
| `growth.slowdown` | How many times as long crops and single saplings take in summer, from 1 to 100. The season changes this further. At 1, they grow at vanilla speed in spring and summer and slower in fall. In winter, saplings are slower still, and crops do not grow outdoors. | `3.0` |

## Build

You need a Java 21 JDK.

```sh
./gradlew build                     # all mods and unit tests
./gradlew runGameTestServer         # tests inside the game
./gradlew :kern:runClient           # start the game with Kern only
./gradlew :wetter:runClient         # start the game with Kern and Wetter
```

## License

[Apache 2.0](LICENSE)
