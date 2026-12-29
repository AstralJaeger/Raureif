package io.github.astraljaeger.raureif.dunst.platform;

import io.github.astraljaeger.raureif.together.ModState;
import io.github.astraljaeger.raureif.together.TestWorld;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** Clock and smoke, for the run with all mods. A filter that has failed stays off, as in the game. */
final class DunstState implements ModState {
    private static final Burning.Reader READER = Burning.reader;
    private static final Filters FILTERS = AirRules.INSTANCE.filters;

    @Override
    public String mod() {
        return DunstMod.ID;
    }

    @Override
    public void reset(MinecraftServer server) {
        TestConditions.reset();
        AirRules.setOtherMod(false);
        AirRules.INSTANCE.filters = FILTERS;
        Burning.reader = READER;
        Burning.forgetFailures();
        AirSync.INSTANCE.forget();
        for (ServerLevel level : server.getAllLevels()) {
            level.getDataStorage().set(AirClockData.FILE, AirClockData.fresh());
            TestWorld.removeData(level, ChunkAir.TYPE);
        }
    }

    @Override
    public void describe(MinecraftServer server, Report report) {
        ServerLevel level = server.overworld();
        report.add("frost of a test", TestConditions.frost);
        report.add("second frost of a test", TestConditions.secondFrost);
        report.add("filter of a test", TestConditions.filter);
        report.add("broken filter of a test", TestConditions.filterFails);
        report.add("other mod for the air", AirRules.hasOtherMod());
        report.add("usual reader", Burning.reader == READER);
        report.add("usual filters", AirRules.INSTANCE.filters == FILTERS);
        // Fires can also burn in tests of other mods.
        report.addForOwnTests(
                "smoke",
                TestWorld.loadedChunks(level).stream()
                        .filter(chunk -> chunk.hasData(ChunkAir.TYPE))
                        .map(chunk -> chunk.getPos() + " " + AirSession.raw(chunk))
                        .toList());
        report.addForOwnTests("rain", AirClockData.clock(level).rainTicks());
    }

    @Override
    public void disturb(ServerLevel level, LevelChunk chunk) {
        TestConditions.frost = -8;
        TestConditions.secondFrost = -5;
        TestConditions.filter = 0.5f;
        TestConditions.filterFails = true;
        AirRules.setOtherMod(true);
        Burning.reader = (where, pos) -> where.getBlockState(pos);
        AirRules.INSTANCE.filters = new Filters();
        AirClockData.of(level.getDataStorage()).advance(20, true);
        AirRules.INSTANCE.add(level, chunk, 50);
    }
}
