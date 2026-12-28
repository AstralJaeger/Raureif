package io.github.astraljaeger.raureif.kern.platform;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.kern.api.HudLine;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * The lines that other mods show next to the season.
 *
 * <p>Must not use client classes, because the server loads this class too.
 */
final class HudLines {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Sorted by mod and name, because mods register in a different order each time. Never shrinks, so IDs stay taken. */
    private final Map<ResourceLocation, Entry> registered = new TreeMap<>(ResourceLocation::compareNamespaced);

    // Copy for drawing, replaced as a whole. Mods register from several threads during setup.
    private volatile Entry[] entries = {};

    static final class Entry {
        private final ResourceLocation id;
        private final Supplier<@Nullable HudLine> line;
        private boolean failed;

        private Entry(ResourceLocation id, Supplier<@Nullable HudLine> line) {
            this.id = id;
            this.line = line;
        }

        /** The line to draw now, or null. One that throws an error is not asked again. */
        @Nullable
        HudLine line() {
            if (failed) {
                return null;
            }
            try {
                return line.get();
            } catch (Throwable e) {
                // The line cannot be blamed if the game runs out of memory. An endless recursion is its own mistake.
                if (e instanceof VirtualMachineError fatal && !(e instanceof StackOverflowError)) {
                    throw fatal;
                }
                failed = true;
                LOGGER.error("HUD line {} failed. It stays hidden until the game is started again.", id, e);
                return null;
            }
        }
    }

    synchronized void register(ResourceLocation id, Supplier<@Nullable HudLine> line) {
        Objects.requireNonNull(line, "line");
        if (registered.putIfAbsent(id, new Entry(id, line)) != null) {
            throw new IllegalArgumentException("HUD line already registered: " + id);
        }
        entries = registered.values().toArray(Entry[]::new);
    }

    /** In the order in which they are drawn. Must not be changed. */
    Entry[] entries() {
        return entries;
    }
}
