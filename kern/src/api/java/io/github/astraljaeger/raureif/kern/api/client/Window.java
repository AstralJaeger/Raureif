package io.github.astraljaeger.raureif.kern.api.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;

/** Windows of any size, made of what the game has. So resource packs change them too. */
@ApiStatus.Experimental
public final class Window {
    /** Text on a window. */
    public static final int TEXT = 0xFF404040;

    private static final ResourceLocation BACKGROUND = ResourceLocation.withDefaultNamespace("textures/gui/demo_background.png");
    private static final ResourceLocation SLOT = ResourceLocation.withDefaultNamespace("container/slot");

    /** Of the picture of the game. */
    private static final int WIDTH = 248;

    private static final int HEIGHT = 166;

    private static final int EDGE = 6;
    private static final int DARK = 0xFF373737;
    private static final int LIGHT = 0xFFFFFFFF;

    private Window() {}

    /** Four pieces of the picture, one from each corner. @param width up to 248, and the height up to 166 */
    public static void draw(GuiGraphics graphics, int x, int y, int width, int height) {
        int left = width / 2;
        int right = width - left;
        int top = height - EDGE;
        graphics.blit(BACKGROUND, x, y, 0, 0, left, top);
        graphics.blit(BACKGROUND, x + left, y, WIDTH - right, 0, right, top);
        graphics.blit(BACKGROUND, x, y + top, 0, HEIGHT - EDGE, left, EDGE);
        graphics.blit(BACKGROUND, x + left, y + top, WIDTH - right, HEIGHT - EDGE, right, EDGE);
    }

    /** @param x of the item in it */
    public static void slot(GuiGraphics graphics, int x, int y) {
        graphics.blitSprite(SLOT, x - 1, y - 1, 18, 18);
    }

    /** Something flat that lies deeper, as a slot does. */
    public static void inset(GuiGraphics graphics, int x, int y, int width, int height, int colour) {
        graphics.fill(x, y, x + width, y + height, LIGHT);
        graphics.fill(x, y, x + width - 1, y + height - 1, DARK);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, colour);
    }
}
