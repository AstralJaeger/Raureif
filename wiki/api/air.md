# Smoke and air

[Wiki](../README.md) | Applies to Raureif: Dunst 0.1.0-alpha.1 on Minecraft 1.21.1

Dunst has an API of its own, `raureif_dunst-api`. It tells you how the air is, and lets your machines give off smoke or hold it back. It is experimental and can still change. Check that `raureif_dunst` is loaded before you use it.

| You want to | Use |
| --- | --- |
| Know the stage of the air in a chunk | `AirApi.get().quality(level, chunkPos)` |
| Know the exact amount of smoke | `AirApi.get().smoke(level, chunkPos)` |
| Know whether acid rain falls on a place | `AirApi.get().isInAcidRain(level, pos)` |
| Know whether there is smoke at all | `AirApi.get().isActive()` |
| Let a machine give off smoke | An entry in the [data map](../packs/emissions.md). If its block state does not show that it burns, `AirApi.get().emit(level, pos, smoke)` about once a minute |
| Hold back smoke | `AirApi.get().registerFilter(id, filter)`, once during mod setup |
| Hear that the air has changed | `AirQualityChangedEvent` |
| Prevent acid rain in a chunk | `AcidRainStartingEvent`, which can be cancelled |

```java
// In the constructor of your mod, if Dunst is loaded: AirExample.register();
public final class AirExample {
    public static void register() {
        AirApi.get().registerFilter(ResourceLocation.fromNamespaceAndPath("yourmod", "chimney"), AirExample::filter);
    }

    /** Wool right above a fire holds back three quarters of its smoke. */
    public static float filter(ServerLevel level, BlockPos source, float smoke) {
        return level.getBlockState(source.above()).is(Blocks.WHITE_WOOL) ? smoke / 4 : smoke;
    }

    /** For a generator that does not show in its block state that it burns something. Call it from its ticker. */
    public static void tickGenerator(ServerLevel level, BlockPos pos, boolean isBurning) {
        if (isBurning && level.getGameTime() % 1_200 == 0) {
            AirApi.get().emit(level, pos, 2); // twice as much as a furnace in a minute
        }
    }

    /** For an alarm: whether players should stay below a roof. */
    public static boolean isSmoggy(ServerLevel level, BlockPos pos) {
        AirQuality air = AirApi.get().quality(level, new ChunkPos(pos));
        return air != null && air.compareTo(AirQuality.SMOG) >= 0;
    }

    /** No acid rain in the first year of a world. Register it with NeoForge.EVENT_BUS.register(AirExample.class). */
    @SubscribeEvent
    public static void onAcidRain(AcidRainStartingEvent event) {
        if (event.getLevel().getGameTime() < 144L * 24_000) {
            event.setCanceled(true);
        }
    }
}
```

- **Asking never loads a chunk** and is fast enough for every tick. For a chunk that is not loaded, `quality` is null and `smoke` is `NaN`.
- **A machine needs only one of the two:** an entry in the data map or `emit`. With both, it counts twice.
- **Machines that run on electricity** should give off nothing.
- **A filter** is asked once a minute for each burning block, and for each call of `emit`. It can only make smoke less. `/raureif air` does not ask it, and shows the smoke before all filters. If it throws an error, Dunst logs it once and does not ask it again until the game is restarted.
- **`AcidRainStartingEvent`** comes once for each chunk and rain, in the first minute of the rain if a player is there to be warned, and otherwise when the rain gets acid. It comes again if the chunk or the world was loaded again. If you cancel it, this rain stays ordinary rain in this chunk.
- **If your mod only knows Kern,** ask `ClimateApi.get().isActiveAt(level, pos, ResourceLocation.parse("raureif_dunst:acid_rain"))`. It gives the same answer as `isInAcidRain`, and false without Dunst.
- **To protect a kind of crop,** use the block tag `raureif_dunst:acid_resistant`. To protect a place, cancel the event for its chunk.
- **Small amounts** from `emit` count together. If less than 0.5 is in a chunk at the end of a minute, it disappears.
- **Smoke in a frost** changes the temperature of Kern, so ask Kern as usual.
- Everything is on the server only. While Raureif is [switched off](../guide/other-season-mods.md), `isActive` is false and all air is clear.
