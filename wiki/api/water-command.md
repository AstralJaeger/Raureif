# The water command

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.2 on Minecraft 1.21.1

Every player can use `/raureif water` to find out about the water where they stand. The command belongs to Kern, and each mod adds its own lines. If two mods registered the same command, the game would only keep one of them. Without any mod that has something to say, the command does not exist.

```java
// In the constructor of your mod, if Kern is loaded: PumpExample.register();
public final class PumpExample {
    public static void register() {
        ClimateApi.get().registerWaterReport(ResourceLocation.fromNamespaceAndPath("yourmod", "pump"), PumpExample::describe);
    }

    private static List<Component> describe(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(Blocks.HOPPER)
                ? List.of(Component.translatable("commands.yourmod.water.pump"))
                : List.of();
    }
}
```

- Register it once during mod setup. Lines are sorted by the ID.
- You get the block where the player stands, and its chunk is loaded. Return an empty list if there is nothing to say.
- Tell players what helps, and not only what is wrong.

This part of the API is experimental and can still change.
