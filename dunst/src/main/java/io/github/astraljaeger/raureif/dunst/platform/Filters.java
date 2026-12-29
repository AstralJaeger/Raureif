package io.github.astraljaeger.raureif.dunst.platform;


import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.dunst.api.EmissionFilter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;

/** What other mods hold back of the smoke. */
final class Filters {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Map<ResourceLocation, Entry> registered = new LinkedHashMap<>();

    // Copy for queries, replaced as a whole. Mods register from several threads during setup.
    private volatile Entry[] entries = {};

    private static final class Entry {
        private final ResourceLocation id;
        private final EmissionFilter filter;
        private boolean failed;

        private Entry(ResourceLocation id, EmissionFilter filter) {
            this.id = id;
            this.filter = filter;
        }

        private float filter(ServerLevel level, BlockPos source, float smoke) {
            if (failed) {
                return smoke;
            }
            try {
                float left = filter.filter(level, source, smoke);
                return left >= 0 ? Math.min(left, smoke) : 0; // also for NaN
            } catch (RuntimeException | LinkageError e) {
                failed = true;
                LOGGER.error("Emission filter {} failed. It is not asked again until the game is restarted.", id, e);
                return smoke;
            }
        }
    }

    synchronized void register(ResourceLocation id, EmissionFilter filter) {
        Objects.requireNonNull(filter, "filter");
        if (registered.putIfAbsent(id, new Entry(id, filter)) != null) {
            throw new IllegalArgumentException("Emission filter already registered: " + id);
        }
        entries = registered.values().toArray(Entry[]::new);
    }

    boolean isEmpty() {
        return entries.length == 0;
    }

    float apply(ServerLevel level, BlockPos source, float smoke) {
        float left = smoke;
        for (Entry entry : entries) {
            if (left > 0) {
                left = entry.filter(level, source, left);
            }
        }
        return left;
    }
}
