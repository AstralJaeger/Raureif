# Getting started with the API

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.1, Raureif: Wetter 0.1.0-alpha.1, Raureif: Hitze 0.1.0-alpha.1, Raureif: Wasser 0.1.0-alpha.1, Raureif: Dunst 0.1.0-alpha.1, Raureif: Zeit 0.1.0-alpha.1 on Minecraft 1.21.1

The BOM keeps the versions of all Raureif artifacts aligned:

```kotlin
dependencies {
    compileOnly(platform("io.github.astraljaeger.raureif:raureif-bom:<version>"))
    compileOnly("io.github.astraljaeger.raureif:raureif_kern-api")
    compileOnly("io.github.astraljaeger.raureif:raureif_wetter-api") // only for weather events
    compileOnly("io.github.astraljaeger.raureif:raureif_hitze-api") // only for heat and cold that players feel
    compileOnly("io.github.astraljaeger.raureif:raureif_wasser-api") // only for limited water
    compileOnly("io.github.astraljaeger.raureif:raureif_dunst-api") // only for smoke
    compileOnly("io.github.astraljaeger.raureif:raureif_zeit-api") // only for aging blocks
}
```

Alphas are on [GitHub Packages](https://github.com/AstralJaeger/Raureif/packages), which needs a GitHub token. Betas and releases go to Maven Central.

```java
if (ModList.get().isLoaded("raureif_kern")) {
    float celsius = ClimateApi.get().temperature(level, pos);
}
```

Keep code that uses the API in its own class, so your mod still loads without Raureif.

## While Raureif is switched off

Raureif is switched off next to [another season mod](../guide/other-season-mods.md). All methods can still be called then: both temperatures are always 15 °C and `season` returns null. If your mod adds something to Raureif, check this on the server before anything it does there:

```java
if (!ClimateApi.get().isActive()) {
    return;
}
```

Client code does not need the check. It should only show what the server sends, because the server can have other mods than the client.
