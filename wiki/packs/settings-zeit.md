# Server settings of Zeit

[Wiki](../README.md) | Applies to Raureif: Zeit 0.1.0-alpha.2 on Minecraft 1.21.1

[Server settings](settings.md) explains where they are and how to change them.

| Setting | Meaning | Default |
| --- | --- | --- |
| `aging.moss` | Some stones outside turn [mossy](../guide/aging.md) | `true` |
| `aging.cracks` | Some bricks outside crack | `true` |
| `aging.speed` | Times the usual speed, from 0.01 to 100. It does not change how many blocks age in the end. | `1.0` |
| `aging.amount` | Times the usual number of blocks that age in the end, from 0 to 4. With 1, that is about 7% of a stone brick wall that is 12 blocks high, and more of a low one. | `1.0` |
| `aging.machineDistance` | Nothing ages within this many blocks of a block with a block entity from another mod, from 1 to 32 | `8` |
| `aging.acidRain` | IDs of [conditions](../api/conditions.md) in which moss does not grow and bricks crack three times as fast | `["raureif_dunst:acid_rain"]` |

- **You can change all of them at any time.** With a larger `amount`, the same places age as before, and some more. A few that would have cracked turn mossy instead. A smaller one does not make any new again.
- **To have no aging at all,** turn off `moss` and `cracks`. Axes and honeycomb still work then.
- **The game rule `randomTickSpeed` at 0** stops aging too. Other values make no difference.
- **To undo it in a place,** operators can use `/raureif aging restore <radius>`. It only renews blocks in places where Zeit could have aged them. That also includes some mossy blocks that somebody has placed: about one in three at the foot of a wall and beside plants and water, few elsewhere, and more with a larger `amount`. Whatever honeycomb, a mod or a machine nearby protects stays as it is.
- **Which blocks will age** depends on the seed of the world and the position. So a build that you copy to another place ages in other spots.
- **A structure of a mod with only plain blocks,** or one that reaches further than `machineDistance`, is not recognised. Use honeycomb there.
- **Claims:** if a claim mod forbids a right-click, axes and honeycomb do nothing there. If it only forbids the use of tools, axes do nothing. Aging itself goes on, because no player does it. A claim mod can prevent it with the [API](../api/aging.md).
- **Next to Immersive Weathering** (`immersive_weathering`), that mod decides how blocks age. Zeit then does nothing and says so in the log.
- **You can remove Zeit at any time.** It has no blocks or items. The log then says that it skips `raureif_zeit:honeycombs` in chunks with honeycomb.
- **Performance:** every 16 seconds, 16 random blocks are looked at in each part of 16 x 16 x 16 blocks above y = 40 near players. Parts without any block that can age are skipped. Chunks that are not loaded are never loaded for this, and nothing is made up for later.
