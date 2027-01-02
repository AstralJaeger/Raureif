package io.github.astraljaeger.raureif.kern.api.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import org.jetbrains.annotations.ApiStatus;

/** A picture that says what it means to the mouse, to those who come with Tab, and to the narrator. */
@ApiStatus.Experimental
public final class Symbol extends AbstractWidget {
    private static final int FOCUS = 0xFF000000;

    /** Draws it at its place. */
    @FunctionalInterface
    public interface Picture {
        void draw(GuiGraphics graphics, int x, int y);
    }

    private final Picture picture;
    private Hint hint;

    public Symbol(int x, int y, int width, int height, Picture picture, Hint hint) {
        super(x, y, width, height, hint.title());
        this.picture = picture;
        show(hint);
    }

    public void setHint(Hint hint) {
        if (!hint.equals(this.hint)) {
            show(hint);
        }
    }

    private void show(Hint hint) {
        this.hint = hint;
        setMessage(hint.title());
        setTooltip(hint.tooltip());
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        RenderSystem.enableBlend(); // as for a button
        picture.draw(graphics, getX(), getY());
        if (isFocused()) {
            graphics.renderOutline(getX() - 1, getY() - 1, width + 2, height + 2, FOCUS);
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, getMessage());
    }

    /** It is no button. */
    @Override
    protected boolean isValidClickButton(int button) {
        return false;
    }
}
