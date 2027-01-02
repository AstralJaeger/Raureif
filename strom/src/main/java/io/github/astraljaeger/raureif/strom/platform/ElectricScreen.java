package io.github.astraljaeger.raureif.strom.platform;

import io.github.astraljaeger.raureif.kern.api.RoomState;
import io.github.astraljaeger.raureif.kern.api.client.DeviceScreen;
import io.github.astraljaeger.raureif.kern.api.client.Hint;
import io.github.astraljaeger.raureif.kern.api.client.Window;
import java.text.NumberFormat;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

/** Two bars: how much energy is stored, and how much the device draws. */
final class ElectricScreen extends DeviceScreen<ElectricMenu> {
    private static final String KEY = "screen.raureif_strom.";
    private static final ResourceLocation STORED = sprite("stored", StromMod.ID);
    private static final ResourceLocation DRAWN = sprite("drawn", StromMod.ID);
    private static final ResourceLocation CHARGE = sprite("charge", StromMod.ID);
    private static final ResourceLocation BATTERY = sprite("battery_slot", StromMod.ID);
    private static final int STORED_WIDTH = 14;
    private static final int STORED_HEIGHT = 48;
    private static final int DRAWN_WIDTH = 104;
    private static final int DRAWN_HEIGHT = 10;
    private static final int STATE_ROW = 56;
    private static final int EMPTY_STORE = 0xFF2A1210;
    private static final int NO_DRAW = 0xFF2E2214;
    private static final int WHITE = 0xFFFFFFFF;

    ElectricScreen(ElectricMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private static ResourceLocation sprite(String name, String mod) {
        return ResourceLocation.fromNamespaceAndPath(mod, name);
    }

    private static Component text(String key, Object... values) {
        return Component.translatable(KEY + key, values);
    }

    /** As people write it in the language of the player, such as 40,000 or 40.000. */
    private String number(int value) {
        Locale locale = Locale.forLanguageTag(minecraft.getLanguageManager().getSelected().replace('_', '-'));
        return NumberFormat.getIntegerInstance(locale).format(value);
    }

    @Override
    protected Component target() {
        return degrees(menu.reading.target());
    }

    @Override
    protected Component targetName() {
        return text("target", menu.reading.target());
    }

    @Override
    @Nullable
    protected String state() {
        return switch (menu.reading.verdict()) {
            case DISABLED -> "disabled";
            case OFF -> "off";
            case NOT_NEEDED -> "idle";
            case OTHERS, ENOUGH -> "enough";
            case NO_POWER, TOO_LITTLE_POWER -> menu.reading.needed() > 0 ? "too_little_power" : null;
            case TOO_WEAK, TOO_OPEN -> "too_weak";
            case MEASURING -> null;
        };
    }

    @Override
    protected Hint stateHint() {
        return state().startsWith("too_") ? Hint.of(text("needs", number(menu.reading.needed()))) : super.stateHint();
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
        symbol(COLUMN - 1, 41, DRAWN_WIDTH + 2, DRAWN_HEIGHT + 2, this::drawDrawn, () -> Hint.onlyForNarrator(drawn()));
        temperature("inside", COLUMN + 25, STATE_ROW, menu.reading::reached);
        temperature("outside", COLUMN + 25, STATE_ROW + 11, menu.reading::outdoors);
        symbol(9, 17, STORED_WIDTH + 2, STORED_HEIGHT + 2, this::drawStored, this::stored);
    }

    private void drawStored(GuiGraphics graphics, int x, int y) {
        Window.inset(graphics, x, y, STORED_WIDTH + 2, STORED_HEIGHT + 2, EMPTY_STORE);
        int height = Mth.ceil(menu.reading.fullness() * STORED_HEIGHT);
        int gone = STORED_HEIGHT - height;
        graphics.blitSprite(STORED, STORED_WIDTH, STORED_HEIGHT, 0, gone, x + 1, y + 1 + gone, STORED_WIDTH, height);
    }

    private Hint stored() {
        return Hint.of(text("stored", number(menu.reading.stored()), number(menu.reading.capacity())));
    }

    private void drawDrawn(GuiGraphics graphics, int x, int y) {
        Window.inset(graphics, x, y, DRAWN_WIDTH + 2, DRAWN_HEIGHT + 2, NO_DRAW);
        int width = Mth.ceil(menu.reading.drawn() * DRAWN_WIDTH / (float) Math.max(1, menu.reading.rated()));
        graphics.blitSprite(DRAWN, DRAWN_WIDTH, DRAWN_HEIGHT, 0, 0, x + 1, y + 1, width, DRAWN_HEIGHT);
        graphics.drawCenteredString(font, drawn(), x + DRAWN_WIDTH / 2 + 1, y + 2, WHITE);
    }

    private Component drawn() {
        return text("per_tick", menu.reading.drawn());
    }

    /** With an arrow from the slot to the store, and the outline of a battery in the empty slot. */
    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        graphics.blitSprite(CHARGE, leftPos + 26, topPos + 54, 11, 7);
        if (!menu.slots.getFirst().hasItem()) {
            graphics.blitSprite(BATTERY, leftPos + ElectricMenu.SLOT_X, topPos + ElectricMenu.SLOT_Y, 16, 16);
        }
    }
}
