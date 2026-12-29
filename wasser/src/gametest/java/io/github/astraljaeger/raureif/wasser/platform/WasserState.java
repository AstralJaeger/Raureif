package io.github.astraljaeger.raureif.wasser.platform;

import io.github.astraljaeger.raureif.together.ModState;
import io.github.astraljaeger.raureif.together.TestWorld;
import io.github.astraljaeger.raureif.wasser.domain.WaterClock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** Clock, droughts and reserves, for the run with all mods. */
final class WasserState implements ModState {
    @Override
    public String mod() {
        return WasserMod.ID;
    }

    @Override
    public void reset(MinecraftServer server) {
        TestConditions.reset();
        WaterRules.setCounting(true);
        WaterRules.setFlowingFluids(false);
        Droughts.INSTANCE.forgetRain();
        LakeSizes.resetBudget();
        for (ServerLevel level : server.getAllLevels()) {
            level.getDataStorage().set(WaterClockData.FILE, WaterClockData.fresh());
            level.removeData(LakeSizes.TYPE);
            level.removeData(WaitingWater.TYPE);
            TestWorld.removeData(level, ChunkWater.TYPE);
        }
    }

    @Override
    public void describe(MinecraftServer server, Report report) {
        ServerLevel level = server.overworld();
        report.add("heat of a test", TestConditions.hot);
        report.add("protected water of a test", String.valueOf(TestConditions.protectedWater));
        report.add("broken protection of a test", TestConditions.protectionFails);
        report.add("counting", WaterRules.isCounting());
        report.add("Flowing Fluids", WaterRules.hasFlowingFluids());
        WaterClock.Saved clock = WaterRules.clock(level).save();
        // Not when it has looked last, because that only follows the calendar.
        report.addForOwnTests("drought", clock.drought());
        report.addForOwnTests("time without rain", clock.sinceRain());
        // Sources can also form in tests of other mods.
        report.addForOwnTests(
                "used water",
                TestWorld.loadedChunks(level).stream()
                        .filter(chunk -> chunk.hasData(ChunkWater.TYPE))
                        .map(chunk -> chunk.getPos().toString())
                        .toList());
    }

    @Override
    public void disturb(ServerLevel level, LevelChunk chunk) {
        TestConditions.hot = true;
        TestConditions.protectedWater = BlockPos.ZERO;
        TestConditions.protectionFails = true;
        WaterRules.setCounting(false);
        WaterRules.setFlowingFluids(true);
        WaterRules.pay(level, chunk);
        WaterClock.Weather hot = new WaterClock.Weather(false, true, true, true, 1, true);
        WaterRules.clock(level).advance(0, 100, hot, () -> false);
        WaterRules.clock(level).advance(100, 100, new WaterClock.Weather(false, false, false, true, 1, true), () -> true);
        WaterRules.clock(level).advance(200, 100, hot, () -> true);
    }
}
