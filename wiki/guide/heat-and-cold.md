# Heat and cold

[Wiki](../README.md) | Applies to Raureif: Hitze 0.1.0-alpha.2 on Minecraft 1.21.1

With Hitze, you are comfortable from 0 to 32 °C. Where it is colder, you get **chilled**, and where it is hotter, **overheated**: from 0 to 100%, as an icon below the season shows. **Everyday cold and heat are only a nuisance and stop at 75%.** Only [blizzards](blizzards.md) and [heatwaves](heatwaves.md) can kill you, and they are good at it.

**What to do**

- **Too cold? Light a fire.** Within 8 blocks of a lit campfire or furnace, you are warm anywhere, even without a roof. In plains, a roof alone is enough on most days.
- **Too hot? Go under a roof,** such as a house, a cave or a tree. In a desert in summer, that is not always enough: get into water, or drink a water bottle.
- **A long way ahead?** Carry a campfire in winter and water bottles in summer, and put [linings](clothes.md) into your armour.
- **Not sure?** Type `/raureif warmth`. It says how warm it feels where you stand, and what helps first.

**What you notice**

| From | Overheated | Chilled |
| --- | --- | --- |
| 25% | The edge of the screen turns orange | Frost at the edge of the screen |
| 50% | You get hungry 1.5 times as fast from what you do | You walk 10% slower |
| 75% | You also mine 20% slower | You also mine 20% slower |
| 100%, only in dangerous weather | You also lose health, again and again | You also lose health, again and again |

The further it is from what is comfortable, the faster this goes. In a comfortable place, you recover quickly. The slower walking and mining and the hunger end when you are 5% below their start. The edge of the screen clears below 25%, and the damage ends below 100%.

**What helps**

| | Against cold | Against heat |
| --- | --- | --- |
| **A roof**, such as a house, glass or a tree | Brings the temperature halfway to 15 °C. Enough down to -15 °C outside. | The same. Enough up to 49 °C outside. |
| **Underground**, below y = 40 with a roof | Always 12 °C | Always 12 °C |
| **A heat source** within 8 blocks, such as a lit campfire or furnace, fire, lava, magma, or a [hot machine](../packs/machines.md) | Enough in any cold, also without a roof and through walls | No |
| **A [heater or cooler](heaters-and-coolers.md)** | In the whole room, in any cold | In the whole room, in any heat |
| **An [electric heater or air conditioner](electric-heating.md)** | In the whole room, if its energy is enough | The same |
| **A [heater or cooler for Create](with-create.md#a-heater-and-a-cooler-that-run-on-rotation)** | In the whole room, if it turns fast enough | The same |
| **Touching water** | No, but it does not make you colder | Enough in any heat |
| **Drinking a water bottle** | No | Takes away 25% at once |
| **Fire Resistance** | No | Enough in any heat |
| **[Linings](clothes.md)** in your armour | Warm ones, and leather armour | Cool ones |

Torches and lava buckets in your hand do nothing. In a late or early frost, any roof is enough in plains and warmer places. In snowy plains, and at night in a taiga, light a fire too.

**How long you can stay outside** depends on the place, the season and the time of day. The first signs come slowly in plains, and within moments in frozen peaks. In winter, nights outside are cold everywhere except in deserts and other hot, dry places. This does not kill you without a blizzard or a heatwave. It only makes you wish that you had built a house. If you really want to know, see [Exact times and damage](../packs/danger-times.md#everyday-heat-and-cold).

- **At the start** of a world and after each respawn, you feel nothing for a short time. `/raureif warmth` shows how much of it is left.
- **In plains, jungles and deserts, any roof is enough all year** without special clothes, except in a desert, savanna or badlands during a [heatwave](heatwaves.md), and in plains in the night of a [blizzard](blizzards.md). In snowy plains, you also need a fire on most days in winter, and at night from late fall to early spring. In a taiga, you need one in winter nights, also by day during a blizzard. In frozen peaks, you need one for most of the year.
- **In the Nether,** it is too hot everywhere, and a roof does not help. Wear one [cool lining](clothes.md), bring water bottles or Fire Resistance, or live with the effects: it never harms you there.
- **Dangerous weather** means [heatwaves](heatwaves.md) and [blizzards](blizzards.md). A heatwave only makes heat dangerous, and a blizzard only cold. Frosts and hail never cost you health.
- **Damage** follows the rules of hunger. On Hard and in Hardcore, it kills you. On Easy and Normal, it stops before that, but on Normal you have almost no health left, so any small hit can kill you. There is none on Peaceful. The armour value and enchantments do not help against it, but a totem works. With [linings](clothes.md), you reach 100% later or not at all.
- **In Creative and Spectator,** you feel nothing. Heat and cold never harm animals, villagers and monsters. Animals can only gain from a [comfortable barn](animals.md).
- **Trains of Create** are no shelter without a [small extra mod](with-create.md#trains-and-other-contraptions).
- **Powder snow** freezes you as in vanilla, and leather armour protects you from that as always. While that costs you health, Hitze does not take any in addition.

The icon below the season also shows whether it is rising or falling. In the inventory, two numbers beside your character show from which (≥) and up to which (≤) temperature you are comfortable. To change what you see, open Mods in the pause menu, select Raureif: Hitze and click Config, or edit `config/raureif_hitze-client.toml`:

| Setting | Meaning | Default |
| --- | --- | --- |
| `display.hud` | Shows the icon and the text | `true` |
| `display.screenEdge` | Strength of the frost and the orange edge, from 0 to 100. 0 turns it off. | `100` |
| `display.protectionTooltip` | Tooltips show the lining of armour, and how much an item protects | `true` |
| `display.inventoryRange` | The inventory shows from which and up to which temperature you are comfortable | `true` |

The edge does not move or flicker, and it is below all texts and menus. The setting Distortion Effects of the game does not change it.
