package io.github.astraljaeger.raureif.wege.platform;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Texts for players who may not have this mod. */
final class Texts {
    /** Read from the file, because the game only knows the language of the player who has opened a world for others. */
    private static final Map<String, String> ENGLISH = new HashMap<>();

    static {
        try (InputStream file = Texts.class.getResourceAsStream("/assets/" + WegeMod.ID + "/lang/en_us.json")) {
            Language.loadFromJson(file, ENGLISH::put);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Texts() {}

    static boolean has(String key) {
        return ENGLISH.containsKey(key);
    }

    /** In the language of the player with this mod, and otherwise in English. */
    static MutableComponent of(String key, Object... arguments) {
        return Component.translatableWithFallback(key, ENGLISH.get(key), arguments);
    }
}
