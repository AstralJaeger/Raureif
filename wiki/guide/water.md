# Limited water

[Wiki](../README.md) | Applies to Raureif: Wasser 0.1.0-alpha.2 on Minecraft 1.21.1

**Small water renews itself only as long as its chunk has water left. Rain fills it up again. Rivers, oceans and large lakes never run out.**

Wasser never removes water that is already there. It only decides whether a new source may form where you or a machine took one.

| Water | What happens |
| --- | --- |
| River, ocean | Endless, as in vanilla |
| Lake with 512 connected sources or more, such as 16 x 16 and 2 deep | Endless too. You can also dig one yourself. |
| Pond, or the 2 x 2 pool | Renews 200 times. Then a hole stays where you take water, until some comes back. |

- **Water comes back** by 1 source per minute, and by 10 while it rains or snows. So an empty chunk is full again after 20 minutes of rain, also while nobody is there. Holes then fill by themselves, one after the other.
- **All small water in a chunk shares its reserve,** also in caves. A chunk is 16 x 16 blocks, and F3 + G shows its borders.
- **Dry biomes,** such as deserts, savannas and badlands, only have 50 sources per chunk. One comes back every 4 minutes, and rain does not help. Swamps and jungles have 400, and 2 come back per minute.
- **In summer,** a [drought](droughts.md) can stop the refill.
- **A new place costs nothing at first.** In the first minute that players spend near a new chunk, all its water renews for free, because springs and waterfalls are still running into place.

## See what is left

Stand at the water and run `/raureif water`. Every player can use it. It shows how much the chunk has left, how fast it comes back, and what helps. If you fill a bucket and less than a quarter is left, a message above the hotbar tells you, at most once a minute.

To change what you see, open Mods in the pause menu, select Raureif: Wasser and click Config, or edit `config/raureif_wasser-client.toml`:

| Setting | Meaning | Default |
| --- | --- | --- |
| `display.hud` | Shows a [drought](droughts.md) with an icon below the season | `true` |
| `display.bucketMessages` | Tells you above the hotbar that the water runs out | `true` |

## What costs water

| You do this | Cost |
| --- | --- |
| Take a bucket out of a pool that renews | 1, for the source that forms again |
| Place water, or let it flow | Nothing. If more sources form from it by themselves, such as the last two of a 2 x 2 pool, each costs 1. |
| Wet a field, grow sugar cane, or push items or mobs with a stream | Nothing. Flowing water is enough for fields and sugar cane, so a hole does no harm. |
| Take water from a cauldron, or let dripstone fill one | Nothing. This works in every drought. |
| Break ice with your hand, or let it melt | Nothing. It becomes water as in vanilla. |
| Take ice with Silk Touch, or use a sponge | 1 for each source that forms again |

A lake that [freezes](ice.md) in winter has the same water in spring as before, also if it had holes.

Most pumps of other mods never take water away, so they work as always. [Pumps and other machines](../packs/pumps.md) lists them.

## If a pond is empty

1. **Wait for rain,** or leave it alone for a while.
2. **Go to a river, an ocean or a large lake.**
3. **Use a pool in another chunk.** Each has its own reserve.
4. **Do not take the last sources.** A hole only fills if two sources are beside it, as in vanilla. If you empty a pool completely, rain does not bring it back.
