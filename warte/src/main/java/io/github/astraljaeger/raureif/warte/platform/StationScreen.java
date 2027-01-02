package io.github.astraljaeger.raureif.warte.platform;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

/** The page of a station. Each line is a widget of its own, so that one can reach it with Tab and the narrator reads it. */
final class StationScreen extends Screen {
    /** A plain window of the game, so that resource packs change it too. */
    private static final ResourceLocation BACKGROUND = ResourceLocation.withDefaultNamespace("textures/gui/demo_background.png");

    private static final int WIDTH = 248;
    private static final int HEIGHT = 166;
    private static final int TEXT = 0xFF404040;
    private static final int MARGIN = 10;
    private static final int GAP = 2;

    private final List<Component> lines;

    private StationScreen(List<Component> lines) {
        super(WarteMod.STATION.get().getName());
        this.lines = lines;
    }

    static void open(List<Component> lines) {
        Minecraft.getInstance().setScreen(new StationScreen(lines));
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return (height - HEIGHT) / 2;
    }

    @Override
    protected void init() {
        int y = top() + 22;
        for (Component line : lines) {
            y += addRenderableWidget(new Line(left() + MARGIN, y, WIDTH - 2 * MARGIN, line)).getHeight() + GAP;
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(left() + WIDTH / 2 - 50, top() + HEIGHT - 27, 100, 20)
                .build());
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.blit(BACKGROUND, left(), top(), 0, 0, WIDTH, HEIGHT);
        graphics.drawString(font, title, left() + (WIDTH - font.width(title)) / 2, top() + 7, TEXT, false);
    }

    /** The weather goes on meanwhile. */
    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** A text that one can reach with Tab. */
    private final class Line extends AbstractWidget {
        private final List<FormattedCharSequence> rows;

        Line(int x, int y, int width, Component text) {
            super(x, y, width, 0, text);
            rows = font.split(text, width - 4);
            height = rows.size() * font.lineHeight + 2;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            for (int i = 0; i < rows.size(); i++) {
                graphics.drawString(font, rows.get(i), getX() + 2, getY() + 2 + i * font.lineHeight, TEXT, false);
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
