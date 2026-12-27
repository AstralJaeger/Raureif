package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateModifier;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.kern.domain.LocalClimate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** Loaded by {@link ClimateApi#get()} through the service file. */
public final class ClimateApiImpl implements ClimateApi {
    private final Map<ResourceLocation, ClimateModifier> modifiers = new LinkedHashMap<>();
    // Copy for queries. Mods register from several threads during setup, and queries must not allocate.
    private volatile ClimateModifier[] active = {};

    @Override
    public SeasonInfo season(ServerLevel level) {
        return KernMod.CALENDAR.info(CalendarData.of(level.getServer()).calendar());
    }

    @Override
    public boolean hasSeasons(ServerLevel level) {
        return level.dimensionTypeRegistration().is(KernMod.HAS_SEASONS);
    }

    @Override
    public float temperature(ServerLevel level, BlockPos pos) {
        boolean seasonal = hasSeasons(level);
        float season = seasonal
                ? CalendarData.of(level.getServer()).calendar().seasonOffset(KernConfig.SEASON_LENGTH.getAsInt())
                : 0f;
        boolean night = seasonal && LocalClimate.isNight(level.getDayTime());
        float biome = level.getBiome(pos).value().getBaseTemperature();
        float result = LocalClimate.temperature(biome, season, night, pos.getY());
        for (ClimateModifier modifier : active) {
            result += modifier.offset(level, pos);
        }
        return result;
    }

    @Override
    public synchronized void registerModifier(ResourceLocation id, ClimateModifier modifier) {
        Objects.requireNonNull(modifier, "modifier");
        if (modifiers.putIfAbsent(id, modifier) != null) {
            throw new IllegalArgumentException("Climate modifier already registered: " + id);
        }
        active = modifiers.values().toArray(ClimateModifier[]::new);
    }
}
