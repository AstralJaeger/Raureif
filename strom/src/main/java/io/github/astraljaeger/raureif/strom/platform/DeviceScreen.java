package io.github.astraljaeger.raureif.strom.platform;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;

/**
 * Target, energy and room of a device. Everything works with a click or with Tab and Enter, and each line is a widget of its own, so that
 * the narrator reads it.
 */
final class DeviceScreen extends AbstractContainerScreen<DeviceMenu> {
    /** A plain window of the game, so that resource packs change it too. */
    private static final ResourceLocation BACKGROUND = ResourceLocation.withDefaultNamespace("textures/gui/demo_background.png");

    private static final int TEXT = 0xFF404040;
    private static final int MARGIN = 10;
    private static final int BUTTON = 20;

    private final List<Line> lines = new ArrayList<>();
    private Line target;

    DeviceScreen(DeviceMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 248;
        imageHeight = 166;
    }

    @Override
    protected void init() {
        super.init();
        lines.clear();
        int left = leftPos + MARGIN;
        int width = imageWidth - 2 * MARGIN;
        int top = topPos + 20;
        addRenderableWidget(step("lower", DeviceMenu.LOWER, left, top));
        target = addRenderableWidget(new Line(left + BUTTON + 4, top, width - 2 * BUTTON - 8, BUTTON, true));
        addRenderableWidget(step("higher", DeviceMenu.HIGHER, left + width - BUTTON, top));
        int y = top + BUTTON + 4;
        for (int i = 0; i < menu.reading.lines().size(); i++) {
            int height = i == 0 ? 30 : 12; // the verdict may need three rows
            lines.add(addRenderableWidget(new Line(left, y, width, height, false)));
            y += height + 1;
        }
        int half = width / 2 - 2;
        int bottom = topPos + imageHeight - MARGIN - BUTTON + 3;
        addRenderableWidget(Button.builder(Component.translatable("screen.raureif_strom.show_room"), button -> {
                    click(DeviceMenu.SHOW_ROOM);
                    onClose(); // or nobody would see the particles
                })
                .bounds(left, bottom, half, BUTTON)
                .build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(left + width - half, bottom, half, BUTTON)
                .build());
        update();
    }

    /** The narrator says the target together with the button, and again after each click, because it is another one then. */
    private Button step(String name, int id, int x, int y) {
        Component says = Component.translatable("screen.raureif_strom." + name);
        return Button.builder(Component.literal(id == DeviceMenu.LOWER ? "-" : "+"), button -> click(id))
                .bounds(x, y, BUTTON, BUTTON)
                .createNarration(usual -> CommonComponents.joinForNarration(menu.reading.target(), says))
                .build();
    }

    private void click(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override
    protected void containerTick() {
        update();
    }

    private void update() {
        target.setMessage(menu.reading.target());
        List<Component> texts = menu.reading.lines();
        for (int i = 0; i < texts.size(); i++) {
            lines.get(i).setMessage(texts.get(i));
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, (imageWidth - font.width(title)) / 2, 7, TEXT, false);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight);
    }

    /** A text that one can reach with Tab. */
    private final class Line extends AbstractWidget {
        private final boolean isCentered;

        Line(int x, int y, int width, int height, boolean isCentered) {
            super(x, y, width, height, Component.empty());
            this.isCentered = isCentered;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            List<FormattedCharSequence> rows = font.split(getMessage(), width - 4);
            int y = getY() + (isCentered ? (height - font.lineHeight) / 2 + 1 : 2);
            for (FormattedCharSequence row : rows) {
                int x = isCentered ? getX() + (width - font.width(row)) / 2 : getX() + 2;
                graphics.drawString(font, row, x, y, TEXT, false);
                y += font.lineHeight;
            }
            if (isFocused()) {
                graphics.renderOutline(getX(), getY(), width, height, 0xFF000000);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            output.add(NarratedElementType.TITLE, getMessage());
        }

        /** It is no button. */
        @Override
        public void playDownSound(SoundManager sounds) {}
    }
}
