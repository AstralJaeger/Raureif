# Aging blocks

[Wiki](../README.md) | Applies to Raureif: Zeit 0.1.0-alpha.2 on Minecraft 1.21.1

**Outside, some stones slowly turn mossy where it is damp, or crack in frost and great heat. An axe makes them new, and honeycomb keeps them as they are.**

| Block | Turns mossy | Cracks |
| --- | --- | --- |
| Cobblestone, also stairs, slabs and walls | Yes | No |
| Stone bricks | Yes | Yes |
| Stairs, slabs and walls of stone bricks | Yes | No |
| Deepslate bricks, deepslate tiles, nether bricks, polished blackstone bricks | No | Yes |

- **Most blocks never change.** The world decides which places can age, and that stays the same. In the end, about 7% of a stone brick wall that is 12 blocks high and stands on grass have aged, and more of a low one: most of them at its foot, and only a few higher up. After about 200 hours, your wall is as old as it gets.
- **Only the look changes.** Shape, direction, water, light and redstone stay the same. Mossy stone brick slabs break a little faster, as in vanilla.
- **Copper** ages as in vanilla.

## Where and how fast

| Place outside | Turns mossy | Cracks |
| --- | --- | --- |
| Beside soil, plants or water | 30% | 2% |
| Below leaves | 15% | 2% |
| One block above soil, plants or water | 12% | 2% |
| On top of a wall | 4% | 3% |
| In the middle of a wall | 1.5% | 2% |
| Below a roof, in a closed room, or below y = 40 | Never | Never |

A roof is anything above that keeps off rain, also glass, a slab or water. Leaves do not count as a roof here. It must reach over the space beside the block. So the walls of a house age on their outer side, unless the roof juts out over them. In the Nether and the End, nothing ages.

This is how long it takes on average until a block that can age has aged. Only hours count in which a player is within 8 chunks and not a spectator, or closer if the simulation distance of the server is smaller, so nothing changes while everybody is away:

| Climate | Moss | Moss at water | Cracks |
| --- | --- | --- | --- |
| Plains | 48 hours, which is one year | 24 | 83 |
| Jungle | 19 | 19 | 56 |
| Taiga | 44 | 44 | 101 |
| Desert | Never | 45 | 95 |

- **Moss** needs more than 2 °C and a damp climate, and grows three times as fast in the rain.
- **Cracks** come while it freezes at night and thaws by day, or when it is 35 °C or hotter by day.
- **In [acid rain](acid-rain.md),** moss does not grow, and bricks crack three times as fast. It does not make more blocks age.

## See it before it happens

- **`/raureif aging preview`** shows particles on the blocks within 16 blocks of you that will age some day, or on the nearest 128 of them: green sparks for moss, orange dots for cracks. Only you see them. If you change something nearby, such as planting a bush at a wall, it can change too.
- **`/raureif aging`** tells you what will become of the block that you look at, and why.

## Make it new

**Right-click with any axe.** It costs one use, as with copper. The same place can age again later, unless you protect it.

- **Mossy blocks that you have placed yourself** usually do not change by accident: if Zeit would not have aged a block in this place, you have to sneak. A message tells you. But where many blocks age, it cannot know this: at the foot of a wall and beside plants and water, about one in three of yours changes without sneaking.
- **With something in the other hand,** such as a torch, food or a shield, the axe does nothing to these blocks unless you sneak. Only a totem of undying does not matter.
- **In the crafting grid,** a mossy block becomes a new one. A cracked one also needs a clay ball.

<details markdown>
<summary>All 13 recipes</summary>

| Recipe | What you need |
| --- | --- |
| ![A crafting table that makes cobblestone from mossy cobblestone](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-zeit-cobblestone-from-mossy-cobblestone.png) | **Cobblestone:** mossy cobblestone |
| ![A crafting table that makes cobblestone slab from mossy cobblestone slab](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-zeit-cobblestone-slab-from-mossy-cobblestone-slab.png) | **Cobblestone slab:** mossy cobblestone slab |
| ![A crafting table that makes cobblestone stairs from mossy cobblestone stairs](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-zeit-cobblestone-stairs-from-mossy-cobblestone-stairs.png) | **Cobblestone stairs:** mossy cobblestone stairs |
| ![A crafting table that makes cobblestone wall from mossy cobblestone wall](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-zeit-cobblestone-wall-from-mossy-cobblestone-wall.png) | **Cobblestone wall:** mossy cobblestone wall |
| ![A crafting table that makes deepslate bricks from cracked deepslate bricks and a clay ball](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-zeit-deepslate-bricks-from-cracked-deepslate-bricks.png) | **Deepslate bricks:** cracked deepslate bricks and a clay ball |
| ![A crafting table that makes deepslate tiles from cracked deepslate tiles and a clay ball](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-zeit-deepslate-tiles-from-cracked-deepslate-tiles.png) | **Deepslate tiles:** cracked deepslate tiles and a clay ball |
| ![A crafting table that makes nether bricks from cracked nether bricks and a clay ball](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-zeit-nether-bricks-from-cracked-nether-bricks.png) | **Nether bricks:** cracked nether bricks and a clay ball |
| ![A crafting table that makes polished blackstone bricks from cracked polished blackstone bricks and a clay ball](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-zeit-polished-blackstone-bricks-from-cracked-polished-blackstone-bricks.png) | **Polished blackstone bricks:** cracked polished blackstone bricks and a clay ball |
| ![A crafting table that makes stone brick slab from mossy stone brick slab](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-zeit-stone-brick-slab-from-mossy-stone-brick-slab.png) | **Stone brick slab:** mossy stone brick slab |
| ![A crafting table that makes stone brick stairs from mossy stone brick stairs](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-zeit-stone-brick-stairs-from-mossy-stone-brick-stairs.png) | **Stone brick stairs:** mossy stone brick stairs |
| ![A crafting table that makes stone brick wall from mossy stone brick wall](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-zeit-stone-brick-wall-from-mossy-stone-brick-wall.png) | **Stone brick wall:** mossy stone brick wall |
| ![A crafting table that makes stone bricks from cracked stone bricks and a clay ball](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-zeit-stone-bricks-from-cracked-stone-bricks.png) | **Stone bricks:** cracked stone bricks and a clay ball |
| ![A crafting table that makes stone bricks from mossy stone bricks](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-zeit-stone-bricks-from-mossy-stone-bricks.png) | **Stone bricks:** mossy stone bricks |

</details>

## Keep it as it is

**Right-click a block from the list above with honeycomb,** in the Overworld. Everything within 8 blocks in each direction then stays as it is, whether it is new or old. Particles show the area for a moment. A castle of 40 x 40 blocks with walls 12 blocks high needs at least 8, about halfway up the walls. If you simply put one right after another, it is about 16.

- **If the block is already protected,** the honeycomb is not used up. To make the area larger, use the next one right outside of it.
- **To end it,** right-click that block with an axe, or break it. If anything else changes the block, such as an explosion, a piston, a machine or a tool like WorldEdit, the area stays protected.
- **To find the honeycomb,** look at a protected block and use `/raureif aging`. If the block with the honeycomb is gone, place any block there and break it to end the protection.

## Always safe

- **Chests, furnaces and everything else with a content** never change.
- **Machines of other mods:** nothing within 8 blocks of them ages, because their structure could need exactly these blocks. The devices of [Glut](heaters-and-coolers.md), [Strom](electric-heating.md) and [Brücke Create](with-create.md) and the [weather station](weather-station.md) do not count.
- **Beside lava, pistons, observers, dispensers and droppers,** nothing ages, so cobblestone generators stay clean.
- **If you remove Zeit,** mossy and cracked blocks stay as they are. They are ordinary blocks of the game.
