# Hail

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.2 on Minecraft 1.21.1

| Block tag | Meaning | Default |
| --- | --- | --- |
| `raureif_wetter:hail_proof` | Crops that hail does not harm | Glow berries |

Hail takes a stage from every crop that extends the vanilla crop class or is in the tag `raureif_wetter:crops`, and is not in `raureif_wetter:hail_proof`. To protect one, put a file at `data/raureif_wetter/tags/block/hail_proof.json` in a datapack. To add one, put it into `raureif_wetter:crops`, which also makes it refuse bone meal in the cold.

- The stage is the property `age` of the block, or whatever a crop of the vanilla class uses for it. Hail lowers it to the next value that exists, and never below the first. All other properties stay.
- **If in doubt, a crop is left alone:** without such a property, with a block entity, if it is two blocks high and not the vanilla pitcher plant, or if it counts its age in its own way. Mods can listen to an [event](../api/weather-events.md) to protect more crops.
- Nothing is dropped, and nothing next to the crop is updated, so observers do not notice it.
