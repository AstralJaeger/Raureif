# Code for other mods

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.1 on Minecraft 1.21.1

If your mod uses the classes of another one, an update of that one can break it, for example because a method is gone. `Guard` of Kern catches such errors. The part of your mod is then off until the game is started again, the log says so in one line, and the game goes on. The Brücken of Raureif use it. It is experimental and can still change.

```java
public final class Windmills {
    private static final Guard GUARD = new Guard("My Mod", "windmills of Create", () -> MyConfig.WINDMILLS.get());

    // Only this method is called from outside. CreateCode is the only class that names a class of Create.
    static void onLevelTick(LevelTickEvent.Post event) {
        GUARD.run(() -> CreateCode.turn(event.getLevel()));
    }
}
```

| Method | Use it for |
| --- | --- |
| `run` | Everything that the setting switches on and off. The setting is asked each time, so a change counts at once. |
| `keepUp` | Code that only remembers something, also while the setting is off |
| `isOn` | Whether `run` would do anything |

- **Keep all foreign classes in one class of yours** that is only touched inside of the guard. Otherwise Java looks for them when your mod is loaded, and the game does not start.
- **Use one guard for each part** that players could do without, so that one broken part does not take the others with it.
- **It catches** all `RuntimeException`s and `LinkageError`s, such as a missing method. The reason is in the debug log with its stack trace. Other errors, such as an endless recursion, still stop the game, and a method that now does something else is not noticed.
