package io.github.astraljaeger.raureif.kern.api.client;

import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;

/** A button of the game with a picture instead of its text. */
@ApiStatus.Experimental
public final class SymbolButton extends Button {
    private static final int SIZE = 16;

    private final Supplier<ResourceLocation> sprite;
    private Hint hint;

    /** @param sprite of 16 x 16 pixels */
    public SymbolButton(int x, int y, int size, Supplier<ResourceLocation> sprite, Hint hint, Runnable onPress) {
        super(x, y, size, size, hint.title(), button -> onPress.run(), DEFAULT_NARRATION);
        this.sprite = sprite;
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
    public void renderString(GuiGraphics graphics, Font font, int colour) {
        graphics.blitSprite(sprite.get(), getX() + (width - SIZE) / 2, getY() + (height - SIZE) / 2, SIZE, SIZE);
    }
}
