# Code for other mods

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.2 on Minecraft 1.21.1

If your mod uses the classes of another one, an update of that one can break it, for example because a method is gone. `Guard` of Kern catches such errors. The part of your mod is then off until the game is started again, the log says so in one line, and the game goes on. The Brücken of Raureif use it. This is the one for the trains of Create, where `Contraptions` is the only class that names a class of Create. It is experimental and can still change.

```java
/** The part for Hitze: roofs and heat sources on contraptions. Only loaded if Hitze is installed. */
final class Shelter {
    static final Guard GUARD =
            new Guard(BrueckeCreateMod.NAME, "roofs and heat sources on contraptions", BrueckeCreateConfig.SHELTER);

    private Shelter() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            if (!event.getLevel().isClientSide()) {
                // Also while the setting is off, or contraptions would be unknown when somebody switches it on.
                GUARD.keepUp(() -> Contraptions.onJoin(event.getEntity()));
            }
        });
        NeoForge.EVENT_BUS.addListener((SurroundingsEvent event) -> GUARD.run(() -> Contraptions.addTo(event)));
    }
}
```

| Method | Use it for |
| --- | --- |
| `run` | Everything that the setting switches on and off. The setting is asked each time, so a change counts at once. |
| `keepUp` | Code that only remembers something, also while the setting is off |
| `isOn` | Whether `run` would do anything |
| `Guard.noteNewerVersion` | Call it once when your mod is loaded, with the version that you have tested. If the player has a newer one, the log says so in one line. |

- **Keep all foreign classes in one class of yours** that is only touched inside of the guard. Otherwise Java looks for them when your mod is loaded, and the game does not start.
- **Use one guard for each part** that players could do without, so that one broken part does not take the others with it.
- **Do not forbid newer versions** of the other mod in your `neoforge.mods.toml`. NeoForge would not start the game at all, although only one part of your mod might be broken, or none.
- **It catches** all `RuntimeException`s and `LinkageError`s, such as a missing method. The reason is in the debug log with its stack trace. Other errors, such as an endless recursion, still stop the game, and a method that now does something else is not noticed.

## Numbers in messages

`LocalNumbers` of Kern writes numbers for a message from the server with the decimal sign of each player: 1.5 in English and 1,5 in German. `exactly(value, decimals)` always has that many decimal places, and `atMost(value, decimals)` leaves out zeros at the end. Use the result as an argument of a translatable text. It is experimental too.
