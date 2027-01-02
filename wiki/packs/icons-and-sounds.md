# Icons and sounds of weather events

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.3 on Minecraft 1.21.1

Resource packs can replace what players see and hear. `<event>` is `hail`, `late_frost`, `early_frost`, `heatwave`, `blizzard` or `thunderstorm`:

| What | Where |
| --- | --- |
| Icon | `assets/raureif_wetter/textures/gui/sprites/event/<event>.png`. It is drawn with 16 × 16 pixels, but the file can be larger. |
| Sound | The sound event `warning.<event>` in `assets/raureif_wetter/sounds.json`, `weather.hail` for falling hail, and `weather.blizzard` for the wind, which is a loop |
| Subtitle | `subtitles.raureif_wetter.warning.<event>` in the language files |

For example, this `sounds.json` plays `assets/yourpack/sounds/siren.ogg` before hail:

```json
{
  "warning.hail": {
    "replace": true,
    "subtitle": "subtitles.raureif_wetter.warning.hail",
    "sounds": ["yourpack:siren"]
  }
}
```
