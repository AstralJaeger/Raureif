package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.Absence;
import io.github.astraljaeger.raureif.wetter.domain.PastWeather;
import io.github.astraljaeger.raureif.wetter.domain.SnowCover;
import io.github.astraljaeger.raureif.wetter.domain.SnowOdds;
import io.github.astraljaeger.raureif.wetter.domain.WeatherLog;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameRules;
import org.jetbrains.annotations.Nullable;

/** The weather and the temperatures of the past in one dimension, and what they have done to snow. */
final class ClimateHistory {
    /** Older snow makes no difference any more. */
    static final long LONGEST = WeatherLog.DAYS * 24_000L;

    /** Chunks that are loaded shortly after each other end at the same time, so they can share results. */
    private static final int END_STEP = 200;

    /** After more than a day, the start does not have to be that exact either. */
    private static final int START_STEP = 1_000;

    private static final long DAY = 24_000;

    /** Degrees between two results. Each column takes one of the two next to it, so no line shows on a slope. */
    private static final float TEMPERATURE_STEP = 0.5f;

    private static final int MOST_RESULTS = 1_024;

    /** Ticks between two exact temperatures, for each day of a season. A year then has 96 of them. */
    private static final int SAMPLE_PER_SEASON_DAY = 1_000;

    /** With this game rule at its usual value, a column gets a turn every 4096 ticks. */
    private static final double USUAL_RANDOM_TICKS = 3;

    /** Smaller chances do not count. */
    private static final double NEVER = 1e-6;

    private record Key(long from, boolean open) {}

    private final ClimateApi climate;
    private final Map<Key, Snow> results = new HashMap<>();

    private int era;
    private int seasonLength;
    private PastWeather planned;
    private float[] samples = {};
    private long firstSample;

    private long end = -1;
    private int limit;
    private double turnsPerTick;
    private Absence absence;

    ClimateHistory(ClimateApi climate) {
        this.climate = climate;
    }

    /**
     * Must be called before each chunk.
     *
     * @param pos any place in a loaded chunk
     */
    void prepare(ServerLevel level, BlockPos pos, WeatherLog log) {
        long now = climate.calendarTime(level);
        long newEnd = now - now % END_STEP;
        int newLimit = WetterConfig.MAX_LAYERS.getAsInt();
        double newTurns = level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING)
                / USUAL_RANDOM_TICKS
                / SnowCover.TICKS_PER_TURN;
        if (newEnd == end && log.era() == era && newLimit == limit && newTurns == turnsPerTick) {
            return;
        }
        if (planned == null || log.era() != era) {
            planned = WeatherSchedules.INSTANCE.planned(level, log.seasonLength());
            samples = new float[0];
        }
        era = log.era();
        seasonLength = log.seasonLength();
        end = newEnd;
        limit = newLimit;
        turnsPerTick = newTurns;
        long step = sampleStep();
        if (end < firstSample + LONGEST || end >= firstSample + (samples.length - 1) * step) {
            firstSample = end - LONGEST;
            samples = new float[(int) (LONGEST / step) + 3];
            for (int i = 0; i < samples.length; i++) {
                samples[i] = climate.usualDayTemperature(level, pos, firstSample + i * step);
            }
        }
        float nightOffset =
                climate.usualNightTemperature(level, pos, end) - climate.usualDayTemperature(level, pos, end);
        absence = new Absence(log.orElse(planned), this::sample, nightOffset, turnsPerTick);
        results.clear();
    }

    private long sampleStep() {
        return (long) seasonLength * SAMPLE_PER_SEASON_DAY;
    }

    private float sample(long time) {
        long step = sampleStep();
        long since = Math.max(0, time - firstSample);
        int index = (int) Math.min(since / step, samples.length - 2);
        return Mth.lerp((since - index * step) / (float) step, samples[index], samples[index + 1]);
    }

    /** Until when chunks are brought up to date. */
    long end() {
        return end;
    }

    /** Whether a chunk is up to date, except for streams that may still wait. */
    boolean isDone(@Nullable GroundTime time) {
        return time != null && !time.isStale(end + END_STEP, era, CatchUp.SHORTEST);
    }

    /** Whether anything changes on the ground at all. */
    boolean hasTurns() {
        return turnsPerTick > 0;
    }

    /** Turns that a column gets in some time. */
    double turns(long ticks) {
        return ticks * turnsPerTick;
    }

    /** @param since {@link GroundTime#UNKNOWN} or the time of the last visit */
    long start(long since) {
        if (since == GroundTime.UNKNOWN || since <= end - LONGEST) {
            return end - LONGEST;
        }
        int step = end - since > DAY ? START_STEP : END_STEP;
        return Math.min(end, (since + step / 2) / step * step);
    }

    /** Degrees that a place is warmer than the one of the samples. */
    float offset(ServerLevel level, BlockPos pos) {
        return climate.usualDayTemperature(level, pos, end) - sample(end);
    }

    /** What snow has done since some time. */
    final class Snow {
        private final long from;
        private final boolean open;
        private final Int2ObjectMap<SnowOdds> byTemperature = new Int2ObjectOpenHashMap<>();

        private Snow(long from, boolean open) {
            this.from = from;
            this.open = open;
        }

        /**
         * @param offset from {@link #offset}
         * @param random from 0 to 1, without 1
         */
        SnowOdds at(float offset, float random) {
            return byTemperature.computeIfAbsent(
                    Mth.floor(offset / TEMPERATURE_STEP + random),
                    (int index) -> absence.snow(from, end, index * TEMPERATURE_STEP, open, limit));
        }

        /** Whether bare ground is still bare for sure, there and wherever it is warmer. */
        boolean staysBare(float coldestOffset) {
            return at(coldestOffset, 0f).chance(0, 0) > 1 - NEVER;
        }
    }

    /**
     * @param from from {@link #start}
     * @param open whether snow can fall there. If not, it only melts.
     */
    Snow snow(long from, boolean open) {
        if (results.size() >= MOST_RESULTS) {
            results.clear();
        }
        return results.computeIfAbsent(new Key(from, open), key -> new Snow(from, open));
    }

    double thawed(long from, float offset, boolean flowing) {
        return absence.thawed(from, end, offset, flowing);
    }

    double turnsInFrost(long from, float offset, boolean flowing) {
        return absence.turnsInFrost(from, end, offset, flowing);
    }
}
