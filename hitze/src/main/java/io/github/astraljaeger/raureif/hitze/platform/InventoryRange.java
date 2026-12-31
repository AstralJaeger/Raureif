package io.github.astraljaeger.raureif.hitze.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;

/**
 * Two short lines in the inventory with the coldest and the hottest that the player can stand. They are to the right of the
 * button for the recipe book, where the game draws nothing. Buttons of other mods are drawn later, so they stay visible.
 */
final class InventoryRange {
    // Within the inventory, in pixels of the GUI. The button ends at 124, the slots begin at 83, and the edge at 172.
    private static final int LEFT = 128;
    private static final int TOP = 62;
    private static final int WIDTH = 43;
    private static final int LINE = 9;

    private static final int COLD = 0x2B4E9B;
    private static final int HOT = 0xA5371F;

    private InventoryRange() {}

    static void onRender(ContainerScreenEvent.Render.Background event) {
        ComfortPayload comfort = ClientComfort.current();
        if (!comfort.counts()
                || !(event.getContainerScreen() instanceof InventoryScreen screen)
                || !HitzeClientConfig.INVENTORY_RANGE.getAsBoolean()) {
            return;
        }
        int x = screen.getGuiLeft() + LEFT;
        int y = screen.getGuiTop() + TOP;
        draw(event.getGuiGraphics(), "coldest", comfort.coldest(), x, y, COLD);
        draw(event.getGuiGraphics(), "hottest", comfort.hottest(), x, y + LINE, HOT);
        boolean hovered = event.getMouseX() >= x
                && event.getMouseX() < x + WIDTH
                && event.getMouseY() >= y
                && event.getMouseY() < y + 2 * LINE;
        if (hovered && screen.getMenu().getCarried().isEmpty()) {
            screen.setTooltipForNextRenderPass(
                    Component.translatable("comfort.raureif_hitze.range", comfort.coldest(), comfort.hottest()));
        }
    }

    private static void draw(GuiGraphics graphics, String limit, int degrees, int x, int y, int color) {
        Font font = Minecraft.getInstance().font;
        graphics.drawString(font, Component.translatable("comfort.raureif_hitze." + limit, degrees), x, y, color, false);
    }
}
