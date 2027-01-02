# HUD lines

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.2 on Minecraft 1.21.1

Your mod can show a line with an icon below the season, without having to find a free place on the screen. Kern draws it in the corner that the player has chosen, and hides it with F1 and F3. This part of the API is experimental and can still change.

```java
// In the constructor of your mod's class for the client, if Kern is loaded: BreathExample.register();
public final class BreathExample {
    // The file is assets/yourmod/textures/gui/sprites/breath.png, with 16 x 16 pixels.
    private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath("yourmod", "breath");

    private static int shown = -1;
    private static HudLine line;

    public static void register() {
        ClimateApi.get().registerHudLine(ResourceLocation.fromNamespaceAndPath("yourmod", "breath"), BreathExample::line);
    }

    /** How much air is left under water. */
    @Nullable
    private static HudLine line() {
        LocalPlayer player = Minecraft.getInstance().player;
        int percent = player == null ? 100 : Math.max(0, 100 * player.getAirSupply() / player.getMaxAirSupply());
        if (percent == 100) {
            return null; // nothing to show
        }
        if (percent != shown) {
            shown = percent;
            line = new HudLine(ICON, Component.translatable("hud.yourmod.breath", percent));
        }
        return line;
    }
}
```

- **Kern asks in every frame.** So keep the line and only build a new one when something has changed, as in the example.
- Keep the text short, because it is not wrapped. Lines of several mods are sorted by their ID, so those of one mod stay together.
- If your code throws an error, Kern logs it and hides the line until the game is started again.
