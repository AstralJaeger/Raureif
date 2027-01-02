package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.kern.api.RoomState;
import io.github.astraljaeger.raureif.kern.api.client.DeviceScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

/** A flame above the fuel, and a thermostat that goes by the weather outside. As in a furnace, the flame says how the fuel is. */
final class FuelScreen extends DeviceScreen<FuelMenu> {
    private static final String KEY = "screen.raureif_glut.";
    private static final ResourceLocation FLAME = ResourceLocation.fromNamespaceAndPath(GlutMod.ID, "flame");
    private static final ResourceLocation FLAME_OUT = ResourceLocation.fromNamespaceAndPath(GlutMod.ID, "flame_out");
    private static final int FLAME_SIZE = 14;
    private static final int STATE_ROW = 48;

    FuelScreen(FuelMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private Component text(String key) {
        return Component.translatable(KEY + key + (menu.reading.heats() ? ".heat" : ".cool"), menu.reading.target());
    }

    @Override
    protected Component target() {
        return text("target");
    }

    @Override
    protected String targetPicture() {
        return "outside";
    }

    @Override
    protected Component targetName() {
        return text("runs");
    }

    @Override
    @Nullable
    protected String state() {
        return switch (menu.reading.state()) {
            case OFF -> "off";
            case IDLE -> "idle";
            case DISABLED -> "disabled";
            case EMPTY, RUNNING -> null;
        };
    }

    @Override
    protected RoomState room() {
        return menu.reading.room();
    }

    @Override
    protected int stateRow() {
        return STATE_ROW;
    }

    @Override
    protected void addMore() {
        temperature("outside", COLUMN + 26, STATE_ROW + 5, menu.reading::outdoors);
    }

    /** With a flame that burns down from above. */
    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        int x = leftPos + FuelMenu.SLOT_X + 1;
        int y = topPos + FuelMenu.SLOT_Y - 18;
        graphics.blitSprite(FLAME_OUT, x, y, FLAME_SIZE, FLAME_SIZE);
        int height = Mth.ceil(menu.reading.flame() * FLAME_SIZE);
        int gone = FLAME_SIZE - height;
        graphics.blitSprite(FLAME, FLAME_SIZE, FLAME_SIZE, 0, gone, x, y + gone, FLAME_SIZE, height);
    }
}
