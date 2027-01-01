# Smoke and smog

[Wiki](../README.md) | Applies to Raureif: Dunst 0.1.0-alpha.2 on Minecraft 1.21.1

**Burning fuel fills the air with smoke, which spreads and slowly clears. Rain washes it out, but rain through smog is acid and slows down crops under the open sky.**

Smoke never harms players, villagers, animals, machines or buildings.

| Air | Smoke in a chunk | What you notice |
| --- | --- | --- |
| Clear | Less than 40 | Nothing |
| Haze | 40 | The distance gets hazy, and the horizon grey-brown |
| Smog | 120 | You see less far, an icon shows it, and [rain gets acid](acid-rain.md) |
| Heavy smog | 360 | You see even less far, but always at least 64 blocks, and acid rain is stronger |

A stage ends at nine tenths of its number, so the air does not change back and forth. Deep in caves, the view stays clear.

To change what you see, open Mods in the pause menu, select Raureif: Dunst and click Config, or edit `config/raureif_dunst-client.toml`:

| Setting | Meaning | Default |
| --- | --- | --- |
| `display.haze` | How much smoke clouds your view, from 0 to 100. 0 turns it off. | `100` |
| `display.hud` | Shows smog and acid rain with an icon below the season | `true` |
| `display.rainWarning` | Warns you above the hotbar before rain turns [acid](acid-rain.md) | `true` |

## Where it comes from

| Burning block | Smoke per minute |
| --- | --- |
| Furnace | 1 |
| Smoker, blast furnace | 2, because they use twice as much fuel |
| Campfire | 0.2, so fewer than five in a chunk make no difference |

- **Only burning fuel counts.** Lava, fire, TNT, candles and machines that run on electricity give off nothing.
- **Machines of other mods** that burn fuel give off smoke too, up to 16 for a large generator. [This list](../packs/machines.md) has those of Create, Mekanism, Immersive Engineering, Powah, Iron Furnaces, EnderIO and Applied Energistics 2. Others give off 1 if they are built on the furnace of the game, or what the pack has chosen.
- **The kind of fuel** makes no difference.

## Where it goes

- **A chunk has one amount of smoke** at every height. A chunk is 16 x 16 blocks, and F3 + G shows its borders. So a high chimney does not help.
- **It spreads** to the chunks around if their air is cleaner.
- **It clears** by 1% per minute, by 8% in rain and by 4% in snow. On dry days with 5 °C or less, it is only 0.5%.
- **Trees help.** Below a closed forest, everything clears three times as fast. With half as many trees, it is twice as fast.
- **While nobody is there,** it goes on clearing.
- **The Nether and the End** have no smoke, because they have no sky.

This is how much you get in the chunk with the most smoke, if everything burns all the time in dry weather and without trees:

| | After 20 minutes | After an hour | After 12 hours | After 10 more minutes of rain |
| --- | --- | --- | --- | --- |
| 1 furnace | 2 | 2 | 2 | 2 |
| 10 furnaces in one chunk | 32 | 37 | 37 | 28 |
| 50 boilers that give off 2 each, in 4 chunks | 160 | 215 | 249 | 157 |
| 500 furnaces in 16 chunks | 413 | 654 | 815 | 467 |

A usual base stays clear, because its furnaces do not burn all the time. Ten in one chunk that never stop are right at the edge of haze. The smoke of a factory does not grow forever: after a few hours, as much clears as is new.

## See how the air is

Every player can run `/raureif air`. It shows the smoke in the chunk where you stand, how much burns there within 16 blocks of you, how fast it clears, and what helps.

## What helps

1. **Burn less at once,** or spread your furnaces over several chunks.
2. **Use electricity** from sun, wind or water.
3. **Plant trees** around the factory. Leaves must be the highest blocks.
4. **Wait for rain.**
5. **Keep a distance.** Three chunks away from the 50 boilers of the table, there is at most haze. For the 500 furnaces, it takes five.

## Smoke against frost

Smoke also has a good side: like the smoky fires of farmers in the past, it keeps out a [late or early frost](hail-and-frosts.md). Haze takes away half of its cold, so 4 °C, and smog all of it. It never gets warmer than without the frost, and in all other weather, smoke changes no temperature. `/raureif air` shows it while it helps.

This counts for everything in the chunk: crops, bees, water, animals and players. In smog, a roof also keeps out the usual cold again, as on any other day. The next chunk can be as cold as ever. A place that was not loaded during a frost can still have its ice.
