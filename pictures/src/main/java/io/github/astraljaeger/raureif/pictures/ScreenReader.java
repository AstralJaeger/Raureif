package io.github.astraljaeger.raureif.pictures;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.narration.NarrationThunk;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** Uses a screen as somebody who cannot see it: with Tab, Enter and the narrator. */
final class ScreenReader {
    /** No screen has so many places for Tab. */
    private static final int MOST = 50;

    /**
     * A place where Tab stops.
     *
     * @param key of its text, or the text itself if it is the same in all languages
     * @param says what the narrator reads
     */
    record Stop(String key, String says) {}

    private ScreenReader() {}

    private static List<AbstractWidget> widgets(Screen screen) {
        return screen.children().stream()
                .filter(AbstractWidget.class::isInstance)
                .map(AbstractWidget.class::cast)
                .toList();
    }

    private static String key(Component text) {
        return text.getContents() instanceof TranslatableContents contents ? contents.getKey() : text.getString();
    }

    static List<String> keys(Screen screen) {
        return widgets(screen).stream().map(widget -> key(widget.getMessage())).toList();
    }

    /** The one with this text, which must be there and visible. */
    static AbstractWidget widget(Screen screen, String key) {
        return widgets(screen).stream()
                .filter(widget -> widget.visible && key(widget.getMessage()).equals(key))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("The screen has no " + key));
    }

    static List<String> texts(Screen screen) {
        return widgets(screen).stream().map(widget -> widget.getMessage().getString()).toList();
    }

    /** The first thing that is put into a text, if it is a number, or else NaN. */
    static double number(Screen screen, String key) {
        return widgets(screen).stream()
                .filter(widget -> key(widget.getMessage()).equals(key))
                .map(widget -> ((TranslatableContents) widget.getMessage().getContents()).getArgs()[0])
                .filter(Number.class::isInstance)
                .mapToDouble(value -> ((Number) value).doubleValue())
                .findFirst()
                .orElse(Double.NaN);
    }

    private static AbstractWidget tab(Screen screen) {
        Minecraft.getInstance().setLastInputType(InputType.KEYBOARD_TAB); // or hints would only follow the mouse
        screen.keyPressed(InputConstants.KEY_TAB, 0, 0);
        if (screen.getFocused() instanceof AbstractWidget widget) {
            return widget;
        }
        throw new IllegalStateException("Tab leads to " + screen.getFocused());
    }

    /** Until it is at the first one again. */
    static List<Stop> walk(Screen screen) {
        List<Stop> stops = new ArrayList<>();
        AbstractWidget first = tab(screen);
        AbstractWidget now = first;
        do {
            stops.add(new Stop(key(now.getMessage()), narration(now)));
            now = tab(screen);
        } while (now != first && stops.size() < MOST);
        return stops;
    }

    static void press(Screen screen, String text) {
        for (int i = 0; i < MOST; i++) {
            if (tab(screen).getMessage().getString().equals(text)) {
                screen.keyPressed(InputConstants.KEY_RETURN, 0, 0);
                return;
            }
        }
        throw new IllegalStateException("Tab does not reach " + text);
    }

    /** Goes to a place with Tab, so that its hint is open. @return what the narrator reads there */
    static String focus(Screen screen, String key) {
        for (int i = 0; i < MOST; i++) {
            AbstractWidget widget = tab(screen);
            if (key(widget.getMessage()).equals(key)) {
                return narration(widget);
            }
        }
        throw new IllegalStateException("Tab does not reach " + key);
    }

    private static String narration(AbstractWidget widget) {
        List<String> texts = new ArrayList<>();
        widget.updateNarration(new NarrationElementOutput() {
            @Override
            public void add(NarratedElementType type, NarrationThunk<?> contents) {
                contents.getText(texts::add);
            }

            @Override
            public NarrationElementOutput nest() {
                return this;
            }
        });
        return String.join(" ", texts);
    }
}
