# Raureif

Small NeoForge mods that make the environment matter in large modpacks. The name is German for hoarfrost.

| Mod | Purpose | Status |
| --- | --- | --- |
| Raureif: Kern | Calendar and local climate, used by all other mods | In development |

Wetter (seasons and weather) and Hitze (heat, cold and climate gear) come next. Target: Minecraft 1.21.1 on NeoForge.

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

- `temperature` is in °C, from -100 to 100. It is the temperature on a spring day at y = 80 or below. Season, night and altitude are added to it. `/raureif climate` shows the result in the game.
- Keys are biomes or biome tags. If several entries match a biome, the last one counts, so put tags first. Packs that load later override earlier ones.
- `/reload` applies changes. If a value is invalid, the log shows an error and the whole file is skipped.
- Only Raureif uses this value. Where vanilla rain falls as snow does not change.

### Settings

The settings are in `config/raureif_kern-server.toml`. To use other values in a single world, put a copy of the file into the `serverconfig` folder of that world.

| Setting | Meaning | Default |
| --- | --- | --- |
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
