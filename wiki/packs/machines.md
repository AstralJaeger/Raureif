# Machines of other mods

[Wiki](../README.md) | Applies to Raureif: Dunst 0.1.0-alpha.2 on Minecraft 1.21.1

**Your machine is not in the list?** [Machines that give off smoke](emissions.md) and [Heat sources](heat-sources.md) show how to add it.

Raureif brings entries for the machines of these mods. They do nothing if the mod is not installed. All of them are tested next to the real mods in the versions of the table. With another version, they work as long as the mod still uses the same names. If a block, a state or a simple saved name is gone, the log says so.

| Mod | Version |
| --- | --- |
| Create | 6.0.10 |
| Mekanism | 10.7.19 |
| Immersive Engineering | 12.4.2-194 |
| Powah | 6.2.10 |
| Iron Furnaces | 4.3.2 |
| EnderIO | 8.2.10-beta |
| Applied Energistics 2 | 19.2.20 |

**Smoke** is what a machine gives off per minute, compared with 1 for a furnace. It follows from the fuel that the machine burns, but never more than 16, and never more than 8 for a furnace. **Heat** warms players, animals and plants within 8 blocks, and keeps water liquid there. The [heaters and coolers of Glut](../guide/heaters-and-coolers.md) and the [electric ones of Strom](../guide/electric-heating.md) have rules of their own for that.

| Block | Smoke with Dunst | Heat |
| --- | --- | --- |
| **Raureif: Glut** | | |
| `raureif_glut:heater`, `cooler` | 0.3, 0.3 | None |
| **Create** | | |
| `create:blaze_burner` | 1 with ordinary fuel, 2 with a blaze cake | With a blaze in it, also without fuel |
| `create:lit_blaze_burner`, an empty one with a flame | None | Always |
| **Mekanism** | | |
| `mekanism:fuelwood_heater` | 1 | While it runs |
| `mekanism:resistive_heater` | None | While it runs |
| `mekanismgenerators:heat_generator` | 2 | While it runs |
| `mekanismgenerators:bio_generator` | 1 | While it runs |
| `mekanismgenerators:gas_burning_generator` | 2 with ethene, none with hydrogen or other gases * | None |
| **Immersive Engineering** | | |
| `immersiveengineering:coke_oven` | 1 | While it runs |
| `immersiveengineering:alloy_smelter` | 2 | While it runs |
| `immersiveengineering:blast_furnace` | 2 | While it runs |
| `immersiveengineering:advanced_blast_furnace` | 4 | While it runs |
| `immersiveengineering:diesel_generator` | 8 * | None |
| `immersiveengineering:furnace_heater` | None, and none from a furnace that it heats | While it runs |
| **Powah** | | |
| `powah:furnator_starter`, `_basic`, `_hardened` | 1, 2, 4 * | None |
| `powah:furnator_blazing`, `_niotic` | 6, 8 * | None |
| `powah:furnator_spirited`, `_nitro` | 12, 16 * | None |
| **Iron Furnaces** | | |
| `ironfurnaces:copper_furnace`, `iron_furnace`, `silver_furnace` | 1.1, 1.3, 1.4 * | While it is lit |
| `ironfurnaces:gold_furnace`, `diamond_furnace` | 1.7, 2.5 * | While it is lit |
| `ironfurnaces:emerald_furnace`, `crystal_furnace` | 5 * | While it is lit |
| `ironfurnaces:obsidian_furnace`, `netherite_furnace`, `million_furnace`, `allthemodium_furnace`, `vibranium_furnace`, `unobtainium_furnace` | 8 * | While it is lit |
| **EnderIO** | | |
| `enderio:stirling_generator` | 2 | While it runs |
| **Applied Energistics 2** | | |
| `ae2:vibration_chamber` | 4 | While it burns |

\* These do not show by their block what they burn, so Dunst asks for their [saved data](emissions.md#saved-data), at most once a minute.

- **Furnaces of Iron Furnaces** give off smoke with fuel, also as a generator. As a factory or with a wireless heater, they use electricity and give off none.
- **A structure** of Immersive Engineering counts once, not once per block, and in the chunk of its main block. Every block of it that shows that it runs gives heat.
- **Powah's Furnator** gives no heat, because nothing in its block shows whether it burns.
- **The Vibration Chamber** burns as much fuel as 1 to 8 furnaces, depending on how much energy its network needs. Nothing in its block shows how much it is, so it always counts as 4.
- **Some machines stand still, but still say that they burn.** Dunst then counts them too: a Furnator that a redstone signal has stopped, and an Iron Furnaces generator whose storage is full. The External Heater goes on counting as a running one if it has a redstone signal but no more energy.
- **All other machines** of these mods give off nothing: solar and wind generators, reactors, lava generators such as the Magmator, and everything that runs on electricity.
- **Armour:** the four pieces of the MekaSuit protect from cold and heat [while they have energy](armour.md).

## Change or remove an entry

A datapack wins against Raureif. Copy only the block that you want to change into [`emissions.json`](emissions.md) or [`heat_sources.json`](heat-sources.md). This takes the smoke of the nitro Furnator down to that of 4 furnaces:

```json
{
  "values": {
    "powah:furnator_nitro": { "smoke": 4, "data": { "burning": true } }
  }
}
```

For no smoke from a machine, use `"smoke": 0`. For no heat, remove its entry in `heat_sources.json`:

```json
{
  "values": {},
  "remove": ["create:blaze_burner"]
}
```

To switch off everything of a mod, use the settings [`smoke.ignoredMods`](settings-dunst.md), [`heat.ignoredMods`](settings-kern.md) and [`exposure.ignoredMods`](settings-hitze.md).
