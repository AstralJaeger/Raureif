package io.github.astraljaeger.raureif.zeit.platform;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.zeit.api.AgingProtection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;

/** What other mods keep as it is. */
final class Protections {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Map<ResourceLocation, Entry> registered = new LinkedHashMap<>();

    // Copy for queries, replaced as a whole. Mods register from several threads during setup.
    private volatile Entry[] entries = {};

    private static final class Entry {
        private final ResourceLocation id;
        private final AgingProtection protection;
        private boolean failed;

        private Entry(ResourceLocation id, AgingProtection protection) {
            this.id = id;
            this.protection = protection;
        }

        /** If nobody can say any more what is protected, everything is. */
        private boolean isProtected(ServerLevel level, BlockPos pos, BlockState state) {
            if (failed) {
                return true;
            }
            try {
                return protection.isProtected(level, pos, state);
            } catch (RuntimeException | LinkageError e) {
                failed = true;
                LOGGER.error("Aging protection {} failed. No block ages any more until the game is restarted.", id, e);
                return true;
            }
        }
    }

    synchronized void register(ResourceLocation id, AgingProtection protection) {
        Objects.requireNonNull(protection, "protection");
        if (registered.putIfAbsent(id, new Entry(id, protection)) != null) {
            throw new IllegalArgumentException("Aging protection already registered: " + id);
        }
        entries = registered.values().toArray(Entry[]::new);
    }

    boolean isProtected(ServerLevel level, BlockPos pos, BlockState state) {
        for (Entry entry : entries) {
            if (entry.isProtected(level, pos, state)) {
                return true;
            }
        }
        return false;
    }
}
