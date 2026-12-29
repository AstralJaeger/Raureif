# Limited water

[Wiki](../README.md) | Applies to Raureif: Wasser 0.1.0-alpha.1 on Minecraft 1.21.1

Wasser has an API of its own, `raureif_wasser-api`. It tells you whether water would renew, and lets you protect some of it. It is experimental and can still change. Check that `raureif_wasser` is loaded before you use it.

| You want to | Use |
| --- | --- |
| Know whether a source would form, or come back after your machine has taken it | `WaterApi.get().canSourceForm(level, pos)` |
| Show how much a chunk has left | `WaterApi.get().reserve(level, pos)` |
| Know whether water is limited at all | `WaterApi.get().isActive()` |
| Make some water endless | `WaterApi.get().registerProtection(id, rule)`, once during mod setup |
| Hear that a source has formed | `WaterSourceFormedEvent` |
| Prevent a drought, or hear that it ends | `DroughtStartingEvent`, which can be cancelled, and `DroughtEndedEvent` |
| Know whether there is a drought | `WaterApi.get().isDrought(level)`, or in Kern's terms, `ClimateApi.get().conditions(level)` contains `raureif_wasser:drought` |

```java
// In the constructor of your mod, if Wasser is loaded: WaterExample.register();
public final class WaterExample {
    public static void register() {
        WaterApi.get().registerProtection(ResourceLocation.fromNamespaceAndPath("yourmod", "well"), WaterExample::isWell);
    }

    /** Water above a lodestone is a well, which never runs dry. */
    public static boolean isWell(ServerLevel level, BlockPos source) {
        return level.getBlockState(source.below()).is(Blocks.LODESTONE);
    }

    /** For a gauge: the redstone signal for the water that is left in a chunk. */
    public static int signal(ServerLevel level, BlockPos pos) {
        WaterReserve reserve = WaterApi.get().reserve(level, pos);
        return reserve == null ? 15 : Math.round(15 * reserve.left() / reserve.most());
    }

    /** For a pump: take a source only if it comes back, so that the pond never gets empty. */
    public static boolean mayPump(ServerLevel level, BlockPos source) {
        return WaterApi.get().canSourceForm(level, source);
    }

    /** No drought in the first year of a world. Register it with NeoForge.EVENT_BUS.register(WaterExample.class). */
    @SubscribeEvent
    public static void onDrought(DroughtStartingEvent event) {
        if (event.getLevel().getGameTime() < 144L * 24_000) {
            event.setCanceled(true);
        }
    }
}
```

- **Asking costs no water** and never loads a chunk, so a machine can do it in every tick. Wasser remembers the size of a lake for 10 to 20 seconds. Ask `canSourceForm` and not the event of NeoForge, which can say no for a moment while a lake is measured.
- **If your machine removes sources,** set the block as usual. The game then lets another one form if Wasser allows it, and that costs 1.
- **If your machine only looks at sources,** nothing changes for it. If it should follow the rules as well, ask `canSourceForm` first.
- **A rule for protection** is asked while water flows, many times per tick, so it has to be fast. If it throws an error, Wasser logs it once and does not ask it again until the game is restarted.
- **`WaterSourceFormedEvent`** does not come for water that somebody places, that melts, or that the world generator makes.
- Everything is on the server only. While Raureif is [switched off](../guide/other-season-mods.md), `isActive` and `isDrought` are false and `reserve` is null.
