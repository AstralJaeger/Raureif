package io.github.astraljaeger.raureif.warte.platform;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.astraljaeger.raureif.kern.api.client.Hint;
import io.github.astraljaeger.raureif.kern.api.client.Symbol;
import io.github.astraljaeger.raureif.kern.api.client.Window;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Three windows to the sky, for today and the next two days. What they mean is in their hints. */
final class StationScreen extends Screen {
    private static final String KEY = "screen.raureif_warte.";
    private static final List<Component> DAYS =
            List.of(text("day.today"), text("day.tomorrow"), text("day.after_tomorrow"));

    private static final int WIDTH = 194;
    private static final int HEIGHT = 112;
    private static final int SKY = 48;
    private static final int FIRST_DAY = 11;
    private static final int NEXT_DAY = 62;
    private static final int SKY_TOP = 19;
    private static final int SIGN_TOP = 87;
    private static final int SIGN = 16;

    /** Of the colours of something that does not come here. */
    private static final float DIM = 0.6f;

    private final StationPage page;

    private StationScreen(StationPage page) {
        super(WarteMod.STATION.get().getName());
        this.page = page;
    }

    static void open(StationPage page) {
        Minecraft.getInstance().setScreen(new StationScreen(page));
    }

    private static Component text(String key) {
        return Component.translatable(KEY + key);
    }

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(WarteMod.ID, name);
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return (height - HEIGHT) / 2;
    }

    @Override
    protected void init() {
        for (int i = 0; i < page.days().size(); i++) {
            StationPage.Day day = page.days().get(i);
            addRenderableWidget(new Symbol(
                    left() + FIRST_DAY + i * NEXT_DAY,
                    top() + SKY_TOP,
                    SKY,
                    SKY,
                    (graphics, x, y) -> draw(graphics, day, x, y),
                    new Hint(DAYS.get(i), day.lines())));
        }
        addSign(73, page.hasBarometer() ? "barometer" : "barometer_missing",
                new Hint(page.sight().getFirst(), page.sight().subList(1, page.sight().size())));
        addSign(105, page.hasSignal() ? "signal_on" : "signal_off", Hint.of(text(page.hasSignal() ? "signal.on" : "signal.off")));
    }

    private void addSign(int x, String name, Hint hint) {
        ResourceLocation sprite = sprite(name);
        addRenderableWidget(new Symbol(
                left() + x, top() + SIGN_TOP, SIGN, SIGN, (graphics, at, y) -> graphics.blitSprite(sprite, at, y, SIGN, SIGN), hint));
    }

    private void draw(GuiGraphics graphics, StationPage.Day day, int x, int y) {
        boolean isThere = !minecraft.getGuiSprites().getSprite(day.picture()).contents().name().equals(MissingTextureAtlasSprite.getLocation());
        float light = day.passesBy() ? DIM : 1;
        graphics.setColor(light, light, light, 1);
        graphics.blitSprite(isThere ? day.picture() : day.usual(), x, y, SKY, SKY);
        graphics.setColor(1, 1, 1, 1);
        if (day.isHazy()) {
            graphics.blitSprite(sprite("sky/haze"), x, y, SKY, SKY);
        }
        if (day.passesBy()) {
            graphics.blitSprite(sprite("sky/passes_by"), x + 33, y + 2, 13, 10);
        }
        if (day.hasMore()) {
            graphics.blitSprite(sprite("sky/more"), x + 39, y + 39, 7, 7);
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        Window.draw(graphics, left(), top(), WIDTH, HEIGHT);
        graphics.drawString(font, title, left() + (WIDTH - font.width(title)) / 2, top() + 6, Window.TEXT, false);
        for (int i = 0; i < DAYS.size(); i++) {
            Component day = DAYS.get(i);
            int middle = left() + FIRST_DAY + i * NEXT_DAY + SKY / 2;
            graphics.drawString(font, day, middle - font.width(day) / 2, top() + SKY_TOP + SKY + 4, Window.TEXT, false);
        }
    }

    /** As in all windows of blocks, the key for the inventory closes it. */
    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (super.keyPressed(key, scanCode, modifiers)) {
            return true;
        }
        if (minecraft.options.keyInventory.isActiveAndMatches(InputConstants.getKey(key, scanCode))) {
            onClose();
            return true;
        }
        return false;
    }

    /** The weather goes on meanwhile. */
    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
