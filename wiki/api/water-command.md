# The water command

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.1 on Minecraft 1.21.1

Every player can use `/raureif water` to find out about the water where they stand. The command belongs to Kern, and each mod adds its own lines. If two mods registered the same command, the game would only keep one of them. Without any mod that has something to say, the command does not exist.

```java
ClimateApi.get().registerWaterReport(
        ResourceLocation.fromNamespaceAndPath("yourmod", "pump"),
        (level, pos) -> List.of(Component.translatable("commands.yourmod.water.pump")));
```

- Register it once during mod setup. Lines are sorted by the ID.
- You get the block where the player stands, and its chunk is loaded. Return an empty list if there is nothing to say.
- Tell players what helps, and not only what is wrong.

This part of the API is experimental and can still change.
