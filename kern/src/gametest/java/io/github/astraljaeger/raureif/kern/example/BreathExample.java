package io.github.astraljaeger.raureif.kern.example;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.HudLine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** The example in the wiki, and nothing else, so that the build proves that it compiles. */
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
