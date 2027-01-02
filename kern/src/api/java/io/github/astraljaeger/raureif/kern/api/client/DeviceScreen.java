package io.github.astraljaeger.raureif.kern.api.client;

import io.github.astraljaeger.raureif.kern.api.LocalNumbers;
import io.github.astraljaeger.raureif.kern.api.RoomState;
import io.github.astraljaeger.raureif.kern.api.menu.DeviceMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * The screen of a {@link DeviceMenu}: its target, its room, and what it does. As a furnace, it only shows pictures, and has words for
 * nothing but what nobody can see. All works with a click or with Tab and Enter, and the narrator has a short name for everything.
 */
@ApiStatus.Experimental
public abstract class DeviceScreen<T extends DeviceMenu> extends AbstractContainerScreen<T> {
    /** Left edge of all that is not about the supply. */
    protected static final int COLUMN = 62;

    private static final String KEY = "screen.raureif_kern.";
    private static final int TOP = 18;
    private static final int BUTTON = 20;
    private static final int DISPLAY = 60;
    private static final int GREY = 0xFF8B8B8B;
    private static final int WHITE = 0xFFFFFFFF;

    private final List<Runnable> updates = new ArrayList<>();

    protected DeviceScreen(T menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    /** What the display between the two buttons says. */
    protected abstract Component target();

    /** A sprite of 9 x 9 pixels before the target, for what it is about. Null if it is the room. */
    @Nullable
    protected String targetPicture() {
        return null;
    }

    /** For the narrator. */
    protected abstract Component targetName();

    /** One of the sprites in the folder {@code device} of Kern. Null if there is nothing that the rest of the screen does not show. */
    @Nullable
    protected abstract String state();

    /** Only asked if there is a state. */
    protected Hint stateHint() {
        Component name = Component.translatable(KEY + "state." + state());
        return state().equals("disabled") ? Hint.of(name) : Hint.onlyForNarrator(name);
    }

    protected abstract RoomState room();

    /** Top of the row with the room and the state. */
    protected abstract int stateRow();

    /** Everything else, with {@link #symbol}. */
    protected abstract void addMore();

    protected static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath("raureif_kern", "device/" + name);
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = (imageWidth - font.width(title)) / 2;
        updates.clear();
        addStep("lower", "-", DeviceMenu.LOWER, COLUMN);
        symbol(COLUMN + BUTTON + 2, TOP, DISPLAY, BUTTON, this::drawTarget, () -> Hint.onlyForNarrator(targetName()));
        addStep("higher", "+", DeviceMenu.HIGHER, COLUMN + BUTTON + DISPLAY + 4);
        int row = stateRow();
        SymbolButton room = addRenderableWidget(new SymbolButton(
                leftPos + COLUMN, topPos + row, BUTTON, () -> sprite("room_" + name(room())), roomHint(), () -> {
                    click(DeviceMenu.SHOW_ROOM);
                    onClose(); // or nobody would see the particles
                }));
        updates.add(() -> room.setHint(roomHint()));
        addMore();
        addState(row + 2);
    }

    private void addState(int y) {
        Symbol symbol = addRenderableWidget(new Symbol(
                leftPos + COLUMN + 86,
                topPos + y,
                16,
                16,
                (graphics, left, top) -> graphics.blitSprite(sprite(state()), left, top, 16, 16),
                Hint.onlyForNarrator(Component.empty())));
        Runnable update = () -> {
            symbol.visible = state() != null;
            if (symbol.visible) {
                symbol.setHint(stateHint());
            }
        };
        update.run();
        updates.add(update);
    }

    /** The narrator says the target together with the button, and again after each click, because it is another one then. */
    private void addStep(String name, String sign, int id, int x) {
        Component says = Component.translatable(KEY + name);
        addRenderableWidget(Button.builder(Component.literal(sign), button -> click(id))
                .bounds(leftPos + x, topPos + TOP, BUTTON, BUTTON)
                .createNarration(usual -> CommonComponents.joinForNarration(targetName(), says))
                .build());
    }

    /** @param x from the left edge of the window, and y from its top */
    protected final void symbol(int x, int y, int width, int height, Symbol.Picture picture, Supplier<Hint> hint) {
        Symbol symbol = addRenderableWidget(new Symbol(leftPos + x, topPos + y, width, height, picture, hint.get()));
        updates.add(() -> symbol.setHint(hint.get()));
    }

    /** A temperature behind a small picture. @param name inside or outside */
    protected final void temperature(String name, int x, int y, Supplier<Float> celsius) {
        symbol(
                x,
                y,
                54,
                10,
                (graphics, left, top) -> {
                    graphics.blitSprite(sprite(name), left, top, 9, 9);
                    graphics.drawString(font, degrees(LocalNumbers.exactly(celsius.get(), 1)), left + 11, top + 1, Window.TEXT, false);
                },
                () -> Hint.onlyForNarrator(Component.translatable(KEY + name, LocalNumbers.exactly(celsius.get(), 1))));
    }

    protected static Component degrees(Object celsius) {
        return Component.translatable(KEY + "degrees", celsius);
    }

    private void drawTarget(GuiGraphics graphics, int x, int y) {
        Window.inset(graphics, x, y, DISPLAY, BUTTON, GREY);
        String picture = targetPicture();
        int before = picture == null ? 0 : 11;
        int left = x + (DISPLAY - before - font.width(target())) / 2;
        if (picture != null) {
            graphics.blitSprite(sprite(picture), left, y + 5, 9, 9);
        }
        graphics.drawString(font, target(), left + before, y + 6, WHITE);
    }

    private Hint roomHint() {
        return Hint.of(Component.translatable(KEY + switch (room()) {
            case OPEN -> "room_open";
            case TOO_LARGE -> "room_too_large";
            default -> "show_room";
        }));
    }

    private static String name(RoomState room) {
        return room.name().toLowerCase(Locale.ROOT);
    }

    private void click(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override
    protected void containerTick() {
        updates.forEach(Runnable::run);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        Window.draw(graphics, leftPos, topPos, imageWidth, imageHeight);
        menu.slots.forEach(slot -> Window.slot(graphics, leftPos + slot.x, topPos + slot.y));
    }
}
