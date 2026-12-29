package io.github.astraljaeger.raureif.wasser.platform;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.wasser.api.WaterProtection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;

/** The rules of other mods for water that always renews. */
final class Protections {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Map<ResourceLocation, Entry> registered = new HashMap<>();

    // Copy for queries, replaced as a whole. Mods register from several threads during setup.
    private volatile Entry[] entries = {};

    private static final class Entry {
        private final ResourceLocation id;
        private final WaterProtection protection;
        private boolean failed;

        private Entry(ResourceLocation id, WaterProtection protection) {
            this.id = id;
            this.protection = protection;
        }

        private boolean isProtected(ServerLevel level, BlockPos source) {
            if (failed) {
                return false;
            }
            try {
                return protection.isProtected(level, source);
            } catch (RuntimeException | LinkageError e) {
                failed = true;
                LOGGER.error("Water protection {} failed. It is not asked again until the game is restarted.", id, e);
                return false;
            }
        }
    }

    synchronized void register(ResourceLocation id, WaterProtection protection) {
        Objects.requireNonNull(protection, "protection");
        if (registered.putIfAbsent(id, new Entry(id, protection)) != null) {
            throw new IllegalArgumentException("Water protection already registered: " + id);
        }
        entries = registered.values().toArray(Entry[]::new);
    }

    boolean isProtected(ServerLevel level, BlockPos source) {
        for (Entry entry : entries) {
            if (entry.isProtected(level, source)) {
                return true;
            }
        }
        return false;
    }
}
