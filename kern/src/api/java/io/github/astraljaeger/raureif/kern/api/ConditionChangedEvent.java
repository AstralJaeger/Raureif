package io.github.astraljaeger.raureif.kern.api;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus when a condition starts or ends in a dimension. Server only, and never while Raureif is
 * switched off, see {@link ClimateApi#isActive()}.
 *
 * <p>It comes at the end of a server tick, after a {@link SeasonChangedEvent} and {@link DayChangedEvent} of the same
 * tick. If several conditions change at once, each has its own event, and in each dimension the ends come before the
 * starts. {@link ClimateApi#conditions} already returns the new state of all dimensions by then.
 *
 * <p>Not fired for conditions that are already active when a dimension is loaded, because they have not just started.
 * Read {@link ClimateApi#conditions} for those. It is not fired either when a dimension is unloaded or the server stops,
 * so forget then what you keep for a dimension.
 */
@ApiStatus.Experimental
public final class ConditionChangedEvent extends Event {
    private final ServerLevel level;
    private final ResourceLocation condition;
    private final boolean active;

    @ApiStatus.Internal
    public ConditionChangedEvent(ServerLevel level, ResourceLocation condition, boolean active) {
        this.level = level;
        this.condition = condition;
        this.active = active;
    }

    public ServerLevel getLevel() {
        return level;
    }

    /** The ID it was registered with, such as {@link ClimateApi#RAIN}. */
    public ResourceLocation getCondition() {
        return condition;
    }

    /** True if the condition has started, false if it has ended. */
    public boolean isActive() {
        return active;
    }
}
