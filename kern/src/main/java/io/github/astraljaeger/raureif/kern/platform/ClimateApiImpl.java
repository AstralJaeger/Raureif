package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateCondition;
import io.github.astraljaeger.raureif.kern.api.ClimateModifier;
import io.github.astraljaeger.raureif.kern.api.HudLine;
import io.github.astraljaeger.raureif.kern.api.PlaceCondition;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.kern.api.WaterReport;
import io.github.astraljaeger.raureif.kern.domain.LocalClimate;
import io.github.astraljaeger.raureif.kern.domain.RecentOffsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

/** Loaded by {@link ClimateApi#get()} through the service file. */
public final class ClimateApiImpl implements ClimateApi {
    /** Comfortable for players, and too warm for frost and snow. */
    private static final float SWITCHED_OFF_TEMPERATURE = 15f;

    private static final LastLevel<Boolean> SEASONAL =
            new LastLevel<>(level -> level.dimensionTypeRegistration().is(KernMod.HAS_SEASONS));

    private static final RecentOffsets YEAR = new RecentOffsets();

    private final Map<ResourceLocation, ClimateModifier> modifiers = new LinkedHashMap<>();
    // Copy for queries. Mods register from several threads during setup, and queries must not allocate.
    private volatile ClimateModifier[] active = {};

    /** Must be called when tags change and when a server has stopped. */
    static void forget() {
        SEASONAL.forget();
        KernMod.LAST_CONDITIONS.forget();
    }

    @Override
    public boolean isActive() {
        return !OtherSeasonMods.isAnyInstalled();
    }

    @Override
    @Nullable
    public SeasonInfo season(ServerLevel level) {
        return isActive() ? KernMod.CALENDAR.info(CalendarData.of(level.getServer()).calendar()) : null;
    }

    @Override
    public long calendarTime(ServerLevel level) {
        return isActive() ? CalendarData.of(level.getServer()).calendar().elapsedTicks() : 0;
    }

    @Override
    public long calendarStart(ServerLevel level) {
        return isActive() ? CalendarData.of(level.getServer()).startTicks() : 0;
    }

    @Override
    @Nullable
    public SeasonInfo clientSeason() {
        return ClientCalendar.current();
    }

    @Override
    public boolean hasSeasons(ServerLevel level) {
        return isActive() && SEASONAL.of(level);
    }

    @Override
    public float temperature(ServerLevel level, BlockPos pos) {
        return temperature(level, pos, LocalClimate.isNight(level.getDayTime()));
    }

    @Override
    public float dayTemperature(ServerLevel level, BlockPos pos) {
        return temperature(level, pos, false);
    }

    @Override
    public float clientTemperature(Level level, BlockPos pos) {
        return level.isClientSide ? ClientClimate.temperature(level, pos) : Float.NaN;
    }

    @Override
    public float clientBaseTemperature(Level level, net.minecraft.core.Holder<Biome> biome, int y) {
        return level.isClientSide ? ClientClimate.baseTemperature(level, biome, y) : Float.NaN;
    }

    @Override
    public float clientGeneralOffset(Level level) {
        return level.isClientSide ? ClientClimate.generalOffset(level) : Float.NaN;
    }

    @Override
    public float usualDayTemperature(ServerLevel level, BlockPos pos, long calendarTime) {
        return isActive() ? usualTemperature(level, pos, calendarTime, false) : SWITCHED_OFF_TEMPERATURE;
    }

    @Override
    public float usualNightTemperature(ServerLevel level, BlockPos pos, long calendarTime) {
        return isActive() ? usualTemperature(level, pos, calendarTime, true) : SWITCHED_OFF_TEMPERATURE;
    }

    @Override
    public boolean isNight(ServerLevel level) {
        return hasSeasons(level) && LocalClimate.isNight(level.getDayTime());
    }

    /** Without modifiers and conditions. */
    private float usualTemperature(ServerLevel level, BlockPos pos, long calendarTime, boolean night) {
        boolean seasonal = hasSeasons(level);
        float season = seasonal ? YEAR.offset(calendarTime, KernConfig.SEASON_LENGTH.getAsInt()) : 0f;
        return LocalClimate.temperature(
                BiomeClimate.yearlyAverage(level.getBiome(pos)),
                season,
                seasonal && night,
                pos.getY(),
                KernConfig.ALTITUDE_COOLING.getAsBoolean());
    }

    private float temperature(ServerLevel level, BlockPos pos, boolean night) {
        if (!isActive()) {
            return SWITCHED_OFF_TEMPERATURE;
        }
        float result = usualTemperature(level, pos, calendarTime(level), night);
        return KernMod.CONDITIONS.addOffsets(level, pos, addModifiers(result, level, pos));
    }

    private float addModifiers(float result, ServerLevel level, BlockPos pos) {
        for (ClimateModifier modifier : active) {
            result += modifier.offset(level, pos);
        }
        return result;
    }

    /** What all modifiers add together at a position. */
    float modifierOffset(ServerLevel level, BlockPos pos) {
        return isActive() ? addModifiers(0f, level, pos) : 0f;
    }

    @Override
    public boolean isSheltered(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource()
                .getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
        if (chunk == null) {
            return false;
        }
        // The chunk returns the highest matching block itself, while Level.getHeight returns the one above it.
        // For an empty column that is one below the world, which must not shelter a position even further down.
        int highest = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
        return highest > pos.getY() && highest >= level.getMinBuildHeight();
    }

    @Override
    public boolean hasHeatSourceNearby(ServerLevel level, BlockPos pos, int radius) {
        if (radius < 0 || radius > MAX_HEAT_RADIUS) {
            throw new IllegalArgumentException("radius must be 0 to " + MAX_HEAT_RADIUS + ": " + radius);
        }
        return HeatSources.isNearby(level, pos, radius);
    }

    @Override
    public boolean isHeatSource(BlockState state) {
        return HeatSources.givesHeat(state);
    }

    @Override
    public synchronized void registerModifier(ResourceLocation id, ClimateModifier modifier) {
        Objects.requireNonNull(modifier, "modifier");
        if (modifiers.putIfAbsent(id, modifier) != null) {
            throw new IllegalArgumentException("Climate modifier already registered: " + id);
        }
        active = modifiers.values().toArray(ClimateModifier[]::new);
    }

    @Override
    public Set<ResourceLocation> conditions(ServerLevel level) {
        return isActive() ? KernMod.CONDITIONS.active(level) : Set.of();
    }

    @Override
    public float dangerousOffset(ServerLevel level, BlockPos pos) {
        return isActive() ? KernMod.CONDITIONS.dangerousOffset(level, pos) : 0f;
    }

    @Override
    public float conditionOffset(ServerLevel level, BlockPos pos, ResourceLocation condition) {
        return isActive() ? KernMod.CONDITIONS.offset(level, pos, condition) : 0f;
    }

    /** What each modifier adds at a position, without those that add nothing. For commands. */
    synchronized Map<ResourceLocation, Float> modifiersAt(ServerLevel level, BlockPos pos) {
        Map<ResourceLocation, Float> result = new LinkedHashMap<>();
        modifiers.forEach((id, modifier) -> {
            float offset = modifier.offset(level, pos);
            if (Math.abs(offset) >= 0.05f) {
                result.put(id, offset);
            }
        });
        return result;
    }

    @Override
    public void registerCondition(ResourceLocation id, ClimateCondition condition) {
        KernMod.CONDITIONS.register(id, condition);
    }

    @Override
    public void registerPlaceCondition(ResourceLocation id, PlaceCondition condition) {
        KernMod.PLACE_CONDITIONS.register(id, condition);
    }

    @Override
    public boolean isActiveAt(ServerLevel level, BlockPos pos, ResourceLocation condition) {
        return isActive()
                && (KernMod.PLACE_CONDITIONS.isActive(level, pos, condition)
                        || conditions(level).contains(condition));
    }

    @Override
    public void registerHudLine(ResourceLocation id, Supplier<@Nullable HudLine> line) {
        KernMod.HUD_LINES.register(id, line);
    }

    @Override
    public void registerWaterReport(ResourceLocation id, WaterReport report) {
        KernMod.WATER.register(id, report);
    }
}
