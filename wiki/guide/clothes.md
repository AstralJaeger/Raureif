# Warm and cool clothes

[Wiki](../README.md) | Applies to Raureif: Hitze 0.1.0-alpha.2 on Minecraft 1.21.1

You can put a lining into any armour for players, one per piece. **It replaces the fire, not the house:** with four warm linings, a roof alone is enough in a blizzard nearly everywhere. But outside, where it is really cold, you only win a little time.

| Worn | Comfortable from | Up to |
| --- | --- | --- |
| Nothing, or most armour without linings | 0 °C | 32 °C |
| Each **warm lining** | 3 °C lower | 1 °C lower |
| Each **cool lining** | 1 °C higher | 3 °C higher |
| Each piece of leather armour | 1 °C lower | No change |
| Four warm linings | -12 °C | 28 °C |
| Four warm linings in leather armour | -16 °C | 28 °C |
| Four cool linings | 4 °C | 44 °C |
| Two of each | -4 °C | 36 °C |

**To put one in,** use a smithing table: the armour in the middle, the lining on the right, and nothing in the place for the template. A new lining replaces the old one, which is lost. You cannot take one out.

| Recipe | What you need |
| --- | --- |
| ![A crafting table that makes a warm lining from 2 wool with a rabbit hide between them](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-hitze-warm-lining.png) | **Warm lining:** rabbit hide or leather between 2 wool |
| ![A crafting table that makes a cool lining from 2 string with paper between them](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-hitze-cool-lining.png) | **Cool lining:** paper between 2 string |
| ![A smithing table that puts a warm lining into an iron chestplate, without a template](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-hitze-warm-lining-smithing.png) | **Put in a warm lining:** any armour for players and the lining, without a template |
| ![A smithing table that puts a cool lining into an iron chestplate, without a template](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-hitze-cool-lining-smithing.png) | **Put in a cool lining:** the same with the other lining |

This is what they do in dangerous weather, at y = 80 or below:

| Weather and place | Four linings that fit, open sky | The same, below a roof |
| --- | --- | --- |
| Blizzard in plains | Safe by day. At night, they only win time. | Safe |
| Blizzard in a taiga or in snowy plains | They only win time | Safe |
| Blizzard in frozen peaks | They only win time, and not much | They only win time. Light a fire. |
| Heatwave in plains | Safe | Safe |
| Heatwave in a desert, savanna or badlands | They only win time | Safe |

If you really want to know how much time, see [Exact times and damage](../packs/danger-times.md#clothes).

- **In a desert,** two cool linings and a roof are enough in every heatwave. **In the Nether,** one cool lining is enough everywhere.
- **Wear what fits the season.** Four warm linings halve your time in a heatwave in plains, and make a house in a desert too hot in summer.
- **The inventory shows** from which (≥) and up to which (≤) temperature you are comfortable, to the right of the button for the recipe book. Tooltips show what each piece does. Neither shows any degrees in Creative. Where players do not feel heat and cold, or where the server has switched linings off, they do nothing. Their tooltip then says so, and the smithing table does not use them up.
- **The MekaSuit** of Mekanism protects by itself [while it has energy](with-mekanism.md).
- **Elytra, pumpkins and heads** cannot have a lining. Animals and monsters gain nothing from one.

| What you do with the armour | The lining |
| --- | --- |
| Upgrade to netherite, trim, dye, enchant, repair with material or Mending, trade | Stays |
| Combine two pieces in an anvil or a grindstone | The one of the first piece stays |
| Combine two pieces in the crafting grid | Is lost, like enchantments and trims |
