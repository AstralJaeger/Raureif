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

## Build

You need a Java 21 JDK.

```sh
./gradlew build                     # all mods and unit tests
./gradlew runGameTestServer         # tests inside the game
./gradlew :kern:runClient           # start the game
```

## License

[Apache 2.0](LICENSE)
