# Server settings

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.2, Raureif: Wetter 0.1.0-alpha.3, Raureif: Hitze 0.1.0-alpha.2, Raureif: Glut 0.1.0-alpha.2, Raureif: Wasser 0.1.0-alpha.2, Raureif: Dunst 0.1.0-alpha.2, Raureif: Zeit 0.1.0-alpha.2 on Minecraft 1.21.1

The settings are in `config/raureif_<mod>-server.toml`, such as `config/raureif_kern-server.toml`. The game creates the files when a world is loaded for the first time. In singleplayer, you can also change them in the game: open Mods in the pause menu, select the mod and click Config. This is not possible while the world is open to LAN.

**To ship your own values with a modpack,** put the files into the folder `defaultconfigs` of the pack. [Presets](presets.md) says how that works, and has files for some kinds of packs.

To use other values in a single world, put a copy of the file into the `serverconfig` folder of that world. Then load the world again, or restart the server. From then on, only the copy counts for that world.

The settings of each mod:

- [Raureif: Kern](settings-kern.md)
- [Raureif: Wetter](settings-wetter.md)
- [Raureif: Hitze](settings-hitze.md)
- [Raureif: Glut](settings-glut.md)
- [Raureif: Wasser](settings-wasser.md)
- [Raureif: Dunst](settings-dunst.md)
- [Raureif: Zeit](settings-zeit.md)
- [Raureif: Brücke Create](../guide/with-create.md#trains-and-other-contraptions)
- [Raureif: Weite](settings-weite.md) and [Raureif: Wege](settings-wege.md). Their files end with `-common.toml` instead, and you can change them in the main menu before there is a world. A copy in `serverconfig` has no effect.
