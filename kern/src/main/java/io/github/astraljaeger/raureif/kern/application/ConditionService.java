package io.github.astraljaeger.raureif.kern.application;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.kern.api.ClimateCondition;
import io.github.astraljaeger.raureif.kern.api.ConditionChangedEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.Event;
import org.slf4j.Logger;

/** Asks the registered conditions whether they are active, and tells other mods when that changes. */
public final class ConditionService {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Function<ServerLevel, DimensionConditions> dimensions;
    private final Consumer<Event> publisher;

    // Replaced as a whole, because mods register from several threads during setup. New ones are added at the end, so
    // the number of a condition never changes.
    private volatile Registration[] registered = {};

    private record Registration(ResourceLocation id, ClimateCondition condition) {}

    /** @param dimensions returns the same object for a dimension as long as it is loaded */
    public ConditionService(Function<ServerLevel, DimensionConditions> dimensions, Consumer<Event> publisher) {
        this.dimensions = dimensions;
        this.publisher = publisher;
    }

    public synchronized void register(ResourceLocation id, ClimateCondition condition) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(condition, "condition");
        for (Registration other : registered) {
            if (other.id().equals(id)) {
                throw new IllegalArgumentException("Climate condition already registered: " + id);
            }
        }
        Registration[] extended = Arrays.copyOf(registered, registered.length + 1);
        extended[registered.length] = new Registration(id, condition);
        registered = extended;
    }

    /** Finds out what has changed in all dimensions, and only then publishes it. */
    public void tick(Iterable<ServerLevel> levels) {
        List<Event> events = null;
        for (ServerLevel level : levels) {
            DimensionConditions dimension = dimensions.apply(level);
            if (update(level, dimension)) {
                events = events == null ? new ArrayList<>() : events;
                addEvents(events, level, dimension.state.ended(), false);
                addEvents(events, level, dimension.state.started(), true);
            }
        }
        if (events != null) {
            events.forEach(publisher);
        }
    }

    /** IDs of the active conditions, in the order of their registration. */
    public Set<ResourceLocation> active(ServerLevel level) {
        return known(level).ids;
    }

    /** Adds the offsets of all active conditions to a temperature. */
    public float addOffsets(ServerLevel level, BlockPos pos, float temperature) {
        return addOffsets(level, pos, temperature, false);
    }

    /** The sum of the offsets of all active conditions that are a danger for players. */
    public float dangerousOffset(ServerLevel level, BlockPos pos) {
        return addOffsets(level, pos, 0f, true);
    }

    /** The offset of one condition, or 0 if it is not active. */
    public float offset(ServerLevel level, BlockPos pos, ResourceLocation id) {
        DimensionConditions dimension = known(level);
        if (dimension.asking) {
            return 0f;
        }
        for (int number : dimension.active) {
            if (registered[number].id().equals(id)) {
                dimension.asking = true;
                try {
                    return offset(level, pos, dimension, number, false);
                } finally {
                    dimension.asking = false;
                }
            }
        }
        return 0f;
    }

    private float addOffsets(ServerLevel level, BlockPos pos, float temperature, boolean onlyDangerous) {
        DimensionConditions dimension = known(level);
        if (dimension.active.length == 0 || dimension.asking) {
            return temperature;
        }
        float result = temperature;
        dimension.asking = true;
        try {
            for (int number : dimension.active) {
                result += offset(level, pos, dimension, number, onlyDangerous);
            }
        } finally {
            dimension.asking = false;
        }
        return result;
    }

    /** Asks the conditions if this is the first query since the dimension was loaded. */
    private DimensionConditions known(ServerLevel level) {
        DimensionConditions dimension = dimensions.apply(level);
        if (!dimension.state.isKnown()) {
            update(level, dimension);
        }
        return dimension;
    }

    private boolean update(ServerLevel level, DimensionConditions dimension) {
        if (dimension.asking) {
            return false;
        }
        Registration[] all = registered;
        dimension.asking = true;
        boolean changed;
        try {
            changed = dimension.state.update(all.length, number -> isActive(level, dimension, number, all[number]));
        } finally {
            dimension.asking = false;
        }
        if (changed) {
            dimension.active = dimension.state.active();
            Set<ResourceLocation> ids = new LinkedHashSet<>();
            for (int number : dimension.active) {
                ids.add(all[number].id());
            }
            dimension.ids = Collections.unmodifiableSet(ids);
        }
        return changed;
    }

    private void addEvents(List<Event> events, ServerLevel level, int[] numbers, boolean active) {
        for (int number : numbers) {
            events.add(new ConditionChangedEvent(level, registered[number].id(), active));
        }
    }

    private boolean isActive(
            ServerLevel level, DimensionConditions dimension, int number, Registration registration) {
        try {
            return registration.condition().isActive(level);
        } catch (Throwable e) {
            switchOff(level, dimension, number, registration, e);
            return false;
        }
    }

    private float offset(
            ServerLevel level, BlockPos pos, DimensionConditions dimension, int number, boolean onlyDangerous) {
        if (dimension.state.hasFailed(number)) {
            return 0f;
        }
        Registration registration = registered[number];
        try {
            ClimateCondition condition = registration.condition();
            return onlyDangerous && !condition.isDangerous() ? 0f : condition.offset(level, pos);
        } catch (Throwable e) {
            switchOff(level, dimension, number, registration, e);
            return 0f;
        }
    }

    /** One broken condition must not stop the server or the others. */
    private static void switchOff(
            ServerLevel level, DimensionConditions dimension, int number, Registration registration, Throwable error) {
        // The condition cannot be blamed if the game runs out of memory. An endless recursion is its own mistake.
        if (error instanceof VirtualMachineError fatal && !(error instanceof StackOverflowError)) {
            throw fatal;
        }
        dimension.state.fail(number);
        LOGGER.error(
                "Climate condition {} failed. It is switched off in {} until the world is loaded again.",
                registration.id(),
                level.dimension().location(),
                error);
    }
}
