# Machines of other mods

[Developer wiki](README.md)

A generator of Mekanism smokes, a Blaze Burner of Create keeps a field warm, and a MekaSuit keeps a player warm. Raureif has no class of any of these mods. All of it is data, and you can add a machine without writing Java.

| File | It says |
| --- | --- |
| `emissions.json` of Dunst | How much smoke a block gives off, and when |
| `heat_sources.json` of Kern | Which blocks give warmth, and when |
| `protection.json` of Hitze | What armour protects from |

*Why data:* a class of another mod can be gone after its next update, and then our mod would not start any more. The name of a block hardly ever changes, and if it does, one machine stops smoking. Only if data cannot say it, there is a [Brücke](writing-a-bruecke.md), which is a mod of its own.

## Add a machine

1. **Look into the source or the jar of the mod,** in the version for our Minecraft. Find out which state of the block shows that it **burns fuel**, not only that it runs. Many electric machines have `lit` or `active` too, and smoke from an electric machine is a bug report.
2. **If no state shows it, look at what it saves.** Take the simplest value, such as `BurnTime`, and always name the states that are known, so that machines that stand still are not asked. Saving must not change the machine or be slow. If a mod does something else while it saves, leave the machine out.
3. **Take the smoke from the fuel** that it uses: as much as a furnace per minute is 1. Round it, and never take more than 16, or 8 for a furnace. If only the main block of a structure has the fuel, only that one may give off smoke.
4. **Add the entry with a condition that the mod is loaded.** If the block also gets hot, add it to `heat_sources.json`.
5. **Let the real machine run.** Add the mod to `packtest/mods.txt` if it is not there, and a test to `PackGameTests` of Dunst that feeds it. Do not trust the source alone.
6. **Add it to [the table](../packs/machines.md)** in the wiki. A test of `together` checks that all entries are there.

This is a whole entry, for a generator of EnderIO:

```json
"enderio:stirling_generator": {
  "neoforge:conditions": [ { "type": "neoforge:mod_loaded", "modid": "enderio" } ],
  "smoke": 2,
  "state": { "powered": "true" }
}
```

[Machines that give off smoke](../packs/emissions.md) and [Heat sources](../packs/heat-sources.md) explain each field.

## What Dunst does with it

About once a minute, each chunk has its turn. Dunst looks at the machines in it, and only if an entry asks for `data`, it lets the game save that one machine and reads the value. This is the only code of a machine that Dunst ever calls, on the server thread. Everything else is the state of the block, which costs nothing.

**Unknown machines are not guessed.** A rule such as "there is fuel in it, so it smokes" would be right for most and wrong for some, and nobody could see why. Machines that are built on the furnace of the game are the exception. `/raureif air sources` lists those that seem to run but have no entry.

*Left on purpose:* water wheels never stop in a drought, and pumps that never take water away stay endless. Both would be more realistic, and would break a factory while its owner sleeps.
