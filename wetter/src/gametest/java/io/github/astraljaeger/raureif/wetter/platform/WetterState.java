package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.together.ModState;
import io.github.astraljaeger.raureif.together.TestWorld;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.SeasonSchedule;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * Events, hail and ice, for the run with all mods. The log of the weather and what {@link CatchUp} makes of it are not here:
 * they notice by themselves in the next tick that the date is another one. They only matter to chunks that a player sees or
 * that get random turns, and there are none of those in this world, except in tests that care for it.
 */
final class WetterState implements ModState {
    @Override
    public String mod() {
        return WetterMod.ID;
    }

    @Override
    public void reset(MinecraftServer server) {
        TestClimate.fix(null);
        TestClimate.startEvent(null);
        // By game time. Tests that run in the same tick would share it.
        Map<?, ?> budgets =
                ObfuscationReflectionHelper.getPrivateValue(SnowLayers.class, SnowLayers.INSTANCE, "budgets");
        Objects.requireNonNull(budgets).clear();
        for (ServerLevel level : server.getAllLevels()) {
            level.getDataStorage().set(WeatherData.FILE, new WeatherData());
            HailStorm.INSTANCE.tick(level, null, 0);
            TestWorld.removeData(level, FrozenWater.TYPE);
        }
    }

    @Override
    public void describe(MinecraftServer server, Report report) {
        ServerLevel level = server.overworld();
        report.add("temperature of a test", TestClimate.fixed());
        report.add("event of a test", TestClimate.event());
        report.add(
                "ice",
                TestWorld.loadedChunks(level).stream()
                        .flatMap(chunk -> FrozenWater.positions(chunk).stream())
                        .map(BlockPos::toShortString)
                        .toList());
        long time = ClimateApi.get().calendarTime(level);
        report.addForOwnTests(
                "event",
                WeatherSchedules.INSTANCE
                        .current(level)
                        .flatMap(plan -> plan.current(time))
                        .map(event -> event.type() + " from " + event.start())
                        .orElse("none"));
    }

    @Override
    public void disturb(ServerLevel level, LevelChunk chunk) {
        TestClimate.fix(3f);
        TestClimate.startEvent(5f);
        FrozenWater.adopt(chunk, chunk.getPos().getBlockAt(8, 200, 8));
        long time = ClimateApi.get().calendarTime(level);
        int length = ClimateApi.get().season(level).seasonLength();
        PlannedEvent event = new PlannedEvent(WeatherEvent.HAIL, time, time + 1, time + 1_000, true);
        WeatherData.of(level.getDataStorage())
                .setSchedule(new SeasonSchedule(
                        time / (length * SeasonSchedule.TICKS_PER_DAY), length, List.of(event), List.of()));
    }
}
