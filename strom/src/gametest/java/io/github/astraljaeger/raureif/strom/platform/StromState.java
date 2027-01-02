package io.github.astraljaeger.raureif.strom.platform;

import io.github.astraljaeger.raureif.together.ModState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** Only what tests can switch. Everything else is in blocks. */
final class StromState implements ModState {
    @Override
    public String mod() {
        return StromMod.ID;
    }

    @Override
    public void reset(MinecraftServer server) {
        TestClimate.fix(null);
    }

    @Override
    public void describe(MinecraftServer server, Report report) {
        report.add("temperature of a test", TestClimate.fixed());
    }

    @Override
    public void disturb(ServerLevel level, LevelChunk chunk) {
        TestClimate.fix(3f);
    }
}
