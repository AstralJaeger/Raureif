# HUD lines

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.1 on Minecraft 1.21.1

Your mod can show a line with an icon below the season, without having to find a free place on the screen. Kern draws it in the corner that the player has chosen, and hides it with F1 and F3. This part of the API is experimental and can still change.

```java
@Mod(value = "yourmod", dist = Dist.CLIENT)
public final class YourModClient {
    // The file is assets/yourmod/textures/gui/sprites/thirst.png, with 16 x 16 pixels.
    private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath("yourmod", "thirst");

    private static int shownThirst = -1;
    private static HudLine line;

    public YourModClient() {
        ClimateApi.get()
                .registerHudLine(ResourceLocation.fromNamespaceAndPath("yourmod", "thirst"), YourModClient::line);
    }

    private static HudLine line() {
        int thirst = ClientThirst.percent(); // your own value
        if (thirst == 0) {
            return null; // nothing to show
        }
        if (thirst != shownThirst) {
            shownThirst = thirst;
            line = new HudLine(ICON, Component.translatable("hud.yourmod.thirst", thirst));
        }
        return line;
    }
}
```

- **Kern asks in every frame.** So keep the line and only build a new one when something has changed, as in the example.
- Keep the text short, because it is not wrapped. Lines of several mods are sorted by their ID, so those of one mod stay together.
- If your code throws an error, Kern logs it and hides the line until the game is started again.
