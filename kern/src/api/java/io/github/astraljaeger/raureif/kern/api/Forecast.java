package io.github.astraljaeger.raureif.kern.api;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;

/**
 * Weather to come, or that is already there. All times are those of {@link ClimateApi#calendarTime}.
 *
 * @param id of the kind of weather, such as {@code raureif_wetter:blizzard}
 * @param reachesHere whether anybody would notice it at the place that was asked for. A blizzard never reaches a desert.
 * @param isHarmful whether it is a danger wherever it reaches, for players or their fields
 * @param warning when all players are told about it
 * @param start its first tick
 * @param end the first tick after it
 */
@ApiStatus.Experimental
public record Forecast(
        ResourceLocation id,
        Component name,
        Kind kind,
        boolean reachesHere,
        boolean isHarmful,
        long warning,
        long start,
        long end) {
    /** What somebody can tell from far away. A later version can add more, so a {@code switch} over them needs a default. */
    public enum Kind {
        COLD,
        HEAT,
        STORM
    }
}
