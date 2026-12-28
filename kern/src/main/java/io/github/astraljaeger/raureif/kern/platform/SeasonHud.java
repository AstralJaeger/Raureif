package io.github.astraljaeger.raureif.kern.platform;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.astraljaeger.raureif.kern.api.HudLine;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.kern.platform.KernClientConfig.HudPosition;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** The line with season and day, and the lines of other mods. */
final class SeasonHud implements LayeredDraw.Layer {
    private static final int WHITE = 0xFFFFFFFF;

    // The text is only built when the date changes. It keeps its own layout and follows a change of language.
    @Nullable
    private SeasonInfo shown;

    private Component text = Component.empty();

    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        // NeoForge hides only the vanilla layers with F1.
        if (minecraft.options.hideGui || minecraft.getDebugOverlay().showDebugScreen()) {
            return;
        }
        HudPosition position = KernClientConfig.POSITION.get();
        int seasonWidth = drawSeason(graphics, minecraft.font, position);
        drawLines(graphics, minecraft.font, position, seasonWidth);
    }

    /** @return width of the text, or 0 if it is not shown */
    private int drawSeason(GuiGraphics graphics, Font font, HudPosition position) {
        SeasonInfo info = ClientCalendar.current();
        if (info == null || !KernClientConfig.SHOW_SEASON.getAsBoolean()) {
            return 0;
        }
        if (info != shown) {
            shown = info;
            text = Component.translatable(
                    "hud.raureif_kern.season",
                    KernCommands.seasonName(info.season()),
                    info.dayOfSeason(),
                    info.seasonLength());
        }
        int width = font.width(text);
        int x = HudLayout.x(position, graphics.guiWidth(), width);
        int y = HudLayout.seasonY(position, graphics.guiWidth(), graphics.guiHeight(), width);
        graphics.drawString(font, text, x, y, WHITE);
        return width;
    }

    private static void drawLines(GuiGraphics graphics, Font font, HudPosition position, int seasonWidth) {
        int y = HudLayout.linesY(position, graphics.guiWidth(), seasonWidth);
        for (HudLines.Entry entry : KernMod.HUD_LINES.entries()) {
            HudLine line = entry.line();
            if (line != null) {
                int width = HudLayout.ICON_WIDTH + font.width(line.text());
                int x = HudLayout.x(position, graphics.guiWidth(), width);
                RenderSystem.enableBlend(); // for icons with half transparent pixels
                graphics.blitSprite(line.icon(), x, y, HudLayout.ICON_SIZE, HudLayout.ICON_SIZE);
                RenderSystem.disableBlend();
                graphics.drawString(font, line.text(), x + HudLayout.ICON_WIDTH, y + HudLayout.TEXT_OFFSET, WHITE);
                y += HudLayout.LINE_HEIGHT;
            }
        }
    }
}
