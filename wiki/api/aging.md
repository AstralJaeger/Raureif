# Aging of blocks

[Wiki](../README.md) | Applies to Raureif: Zeit 0.1.0-alpha.2 on Minecraft 1.21.1

Zeit has an API of its own, `raureif_zeit-api`. It tells you what becomes of a block, and lets you keep blocks as they are. It is experimental and can still change. Check that `raureif_zeit` is loaded before you use it.

| You want to | Use |
| --- | --- |
| Know what a block turns into some day | `AgingApi.get().next(level, pos)` |
| Know what a mossy or cracked block was before | `AgingApi.get().renewed(state)` |
| Know whether honeycomb or a mod keeps a place as it is | `AgingApi.get().isProtected(level, pos)` |
| Know whether blocks age at all | `AgingApi.get().isActive()` |
| Keep places as they are, such as a claim | `AgingApi.get().registerProtection(id, protection)`, once during mod setup |
| Prevent a single change | `BlockAgingEvent`, which can be cancelled |
| Hear that a block has aged | `BlockAgedEvent` |
| Let your blocks age | An entry in the [data map](../packs/aging.md) |

```java
// In the constructor of your mod, if Zeit is loaded: AgingExample.register();
public final class AgingExample {
    public static void register() {
        AgingApi.get().registerProtection(ResourceLocation.fromNamespaceAndPath("yourmod", "beacon"), AgingExample::isProtected);
    }

    /** Whatever stands right on the base of a beacon stays as it is. */
    public static boolean isProtected(ServerLevel level, BlockPos pos, BlockState state) {
        return level.getBlockState(pos.below()).is(BlockTags.BEACON_BASE_BLOCKS);
    }

    /** For a tool that tells a builder what will become of a block. */
    public static Optional<BlockState> lookAhead(ServerLevel level, BlockPos pos) {
        return AgingApi.get().next(level, pos);
    }

    /** No cracked stone bricks in the first year of a world. Register it with NeoForge.EVENT_BUS.register(AgingExample.class). */
    @SubscribeEvent
    public static void onAging(BlockAgingEvent event) {
        if (event.getAfter().is(Blocks.CRACKED_STONE_BRICKS) && event.getLevel().getGameTime() < 144L * 24_000) {
            event.setCanceled(true);
        }
    }

    /** Counts what has aged. */
    public static int aged;

    @SubscribeEvent
    public static void onAged(BlockAgedEvent event) {
        aged++;
    }
}
```

- **Asking never loads a chunk.** For a chunk that is not loaded, `next` is empty and `isProtected` is true.
- **`next` is about the place as it is now.** If somebody plants something beside the block, the answer can change.
- **A protection** is better than the event for a place that should never age, because players also see it in `/raureif aging` and the preview. It is asked for each block that would age, and for all of them in a preview, so it should be fast. If it throws an error, Zeit logs it once, and nothing ages any more until the game is restarted, because nobody knows then what is protected.
- **`BlockAgingEvent`** comes right before the change. If you cancel it, Zeit tries again after an hour or more.
- **Neighbours are not updated** when a block ages. Clients get the new block as usual.
- Everything is on the server only. While Raureif is [switched off](../guide/other-season-mods.md), `isActive` is false and nothing ages.
