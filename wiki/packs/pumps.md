# Pumps and other machines

[Wiki](../README.md) | Applies to Raureif: Wasser 0.1.0-alpha.1 on Minecraft 1.21.1

[Limited water](../guide/water.md) only counts sources that really form. Most machines never take a source away, so none has to form, and they work as without Wasser. This is how the versions for Minecraft 1.21.1 behave with their default settings:

| Machine | What it does | With Wasser |
| --- | --- | --- |
| Mekanism: Electric Pump | Leaves water sources in place | Endless as before |
| Immersive Engineering: Fluid Pump | Needs a source with two others beside it, and takes none away | Endless as before |
| Industrial Foregoing: Water Condensator | Counts the sources beside it | Endless as before |
| Modern Industrialization: water pumps | Count the sources around them | Endless as before |
| PneumaticCraft: Gas Lift | Leaves a source with two others beside it | Endless as before |
| Create: open pipe | Leaves the source if it would come back at once | Costs nothing. Once the chunk is empty, it takes the sources of a pool. |
| Create: Hose Pulley | Endless from 10,000 blocks on, otherwise it takes the water away | The same. Sources that form again cost 1 each. |
| EnderIO: Drain | Takes sources away | Each one that forms again costs 1 |
| Industrial Foregoing: Fluid Collector | Takes sources away | Each one that forms again costs 1 |
| Sinks, and blocks that make their own water | Need no source | Not affected |

- **Nothing breaks and no fluid is lost.** For a machine, a hole looks like any other place without water.
- **A machine that takes 1 bucket per second** uses up a usual chunk in 3 to 4 minutes. It needs water with 512 connected sources, or a river or an ocean.
- **To find out why a machine gets no water,** stand beside it and run `/raureif water`.
- **Flowing Fluids** decides itself how water moves. Next to it, Wasser switches its rules off and says so in the log.
- If another mod has changed the flowing water of the game so much that Wasser cannot count, all water behaves as in vanilla. The log says so at the start.

To make the water of a mod endless, its developer can use the [API](../api/limited-water.md). A pack can only choose [by biome](limited-water.md).

What else changes for machines is on the pages about [Create](../guide/with-create.md), [Mekanism](../guide/with-mekanism.md) and [Immersive Engineering](../guide/with-immersive-engineering.md).
