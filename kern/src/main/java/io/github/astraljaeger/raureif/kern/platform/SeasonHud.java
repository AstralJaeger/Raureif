package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** The line with season and day. */
final class SeasonHud implements LayeredDraw.Layer {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int MARGIN = 2;

    /** Below the two rows of effect icons, which end at 51. */
    private static final int BELOW_EFFECTS = 54;

    /**
     * From the bottom of the screen. The chat ends at 40, its line for delayed messages at 31, and the slot for the
     * off hand starts at 23.
     */
    private static final int BELOW_CHAT = 31;

    /** From the middle of the screen to the left end of the hearts, the experience bar and the hotbar. */
    private static final int HALF_HOTBAR = 91;

    // The text is only built when the date changes. It keeps its own layout and follows a change of language.
    @Nullable
    private SeasonInfo shown;

    private Component text = Component.empty();

    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        SeasonInfo info = ClientCalendar.current();
        // NeoForge hides only the vanilla layers with F1.
        if (info == null
                || !KernClientConfig.SHOW_SEASON.getAsBoolean()
                || minecraft.options.hideGui
                || minecraft.getDebugOverlay().showDebugScreen()) {
            return;
        }
        if (info != shown) {
            shown = info;
            text = Component.translatable(
                    "hud.raureif_kern.season",
                    KernCommands.seasonName(info.season()),
                    info.dayOfSeason(),
                    info.seasonLength());
        }
        int x = MARGIN;
        int y = MARGIN;
        switch (KernClientConfig.POSITION.get()) {
            case TOP_LEFT -> {}
            case TOP_RIGHT -> {
                x = graphics.guiWidth() - minecraft.font.width(text) - MARGIN;
                y = BELOW_EFFECTS;
            }
            case BOTTOM_LEFT -> {
                // In a narrow window the line would run into the hearts, so it stays at the top left there.
                if (x + minecraft.font.width(text) <= graphics.guiWidth() / 2 - HALF_HOTBAR) {
                    y = graphics.guiHeight() - BELOW_CHAT;
                }
            }
        }
        graphics.drawString(minecraft.font, text, x, y, WHITE);
    }
}
