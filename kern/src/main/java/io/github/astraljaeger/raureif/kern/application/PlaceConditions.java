package io.github.astraljaeger.raureif.kern.application;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.kern.api.PlaceCondition;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;

/** What mods know about single places. */
public final class PlaceConditions {
    private static final Logger LOGGER = LogUtils.getLogger();

    // Mods register from several threads during setup.
    private final Map<ResourceLocation, PlaceCondition> registered = new ConcurrentHashMap<>();
    private final Set<ResourceLocation> failed = ConcurrentHashMap.newKeySet();

    public void register(ResourceLocation id, PlaceCondition condition) {
        Objects.requireNonNull(condition, "condition");
        if (registered.putIfAbsent(Objects.requireNonNull(id, "id"), condition) != null) {
            throw new IllegalArgumentException("Place condition already registered: " + id);
        }
    }

    public boolean isActive(ServerLevel level, BlockPos pos, ResourceLocation id) {
        PlaceCondition condition = registered.get(id);
        if (condition == null || failed.contains(id)) {
            return false;
        }
        try {
            return condition.isActive(level, pos);
        } catch (RuntimeException | LinkageError e) {
            failed.add(id);
            LOGGER.error("Place condition {} failed. It is not asked again until the game is restarted.", id, e);
            return false;
        }
    }
}
