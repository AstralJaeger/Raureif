# Snow and blocks

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.3 on Minecraft 1.21.1

| Block tag | Meaning | Default |
| --- | --- | --- |
| `raureif_wetter:no_snow` | Blocks that snow never lies on | Pistons, observers, redstone lamps and other full redstone blocks, TNT, magma block |
| `raureif_wetter:snow_replaceable` | Blocks that snow may replace | None |

Without any tag, snow only lies on blocks with a full top that let no light through, and on the leaves of trees. It never lies on a block with a block entity, such as most machines, and never replaces one. So you only need `no_snow` for full, opaque blocks without a block entity, such as the casing of a large machine. Put a file at `data/raureif_wetter/tags/block/no_snow.json` in a datapack:

```json
{
  "values": ["yourmod:reactor_casing"]
}
```

What snow replaces is gone for good and does not come back in spring. If you add short grass to `snow_replaceable`, there is none left after the first winter.

**Snow! Real Magic!** has its own rules for snow. For Wetter's snow, turn on `forceVanillaIceSnowLogic` and turn off `naturalMelting` in its settings. This follows from its source code and is not tested yet.
