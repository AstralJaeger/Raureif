# Server settings of Hitze

[Wiki](../README.md) | Applies to Raureif: Hitze 0.1.0-alpha.2 on Minecraft 1.21.1

[Server settings](settings.md) explains where they are and how to change them.

| Setting | Meaning | Default |
| --- | --- | --- |
| `exposure.mode` | Whether players feel heat and cold: `AUTO`, `ON` or `OFF`. **`OFF` removes all effects** on players. With `AUTO`, they feel them except next to [another temperature mod](other-temperature-mods.md). | `AUTO` |
| `exposure.rate` | How many times as fast as usual players cool down and overheat, from 0.1 to 10. They recover as usual. | `1.0` |
| `exposure.damage` | Heat and cold cost health in dangerous weather. Without it, only the other effects stay. | `true` |
| `exposure.ignoredMods` | IDs of mods whose armour has no [protection](armour.md) of its own, such as `mekanism`. Linings in it still count. A change counts at once, but tooltips of players who are online only show it after they have joined again. | None |
| `linings.enabled` | [Linings](../guide/clothes.md) in armour protect. Off, they stay in the armour without an effect, and nobody can put in new ones. Leather armour and armour of other mods still protect. A change counts at once, but tooltips and the smithing table of players who are online only show it after they have joined again. | `true` |
| `animals.enabled` | Comfortable animals grow up and can breed again sooner. Does not depend on `exposure.mode`. | `true` |
| `animals.speed` | About how many times as fast as usual they do so, from 1 to 4. With 1, nothing changes. | `1.5` |

Hitze looks at each player once per second. It searches for a heat source only where it is too cold. If another mod has changed how players get hungry, the log says so at the start, and heat does not make them hungrier. It looks at each animal every 40 seconds, and only if it is growing up or waiting to breed. For somebody who sits, such as in a minecart or on a chair, the block of the seat counts, so the seat itself is no roof. You can remove Hitze from a world at any time, and nothing of its effects stays. Armour stays as it is, only without its lining, and loose linings are gone.
