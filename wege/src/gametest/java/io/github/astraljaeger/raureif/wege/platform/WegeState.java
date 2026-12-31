package io.github.astraljaeger.raureif.wege.platform;

import io.github.astraljaeger.raureif.together.ModState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** What is known about villages, for the run with all mods. It is only there to save time, and the same is found out again. */
final class WegeState implements ModState {
    @Override
    public String mod() {
        return WegeMod.ID;
    }

    @Override
    public void reset(MinecraftServer server) {
        Villages.forget();
    }

    /** Tests of other mods make land too, and remains with it. */
    @Override
    public void describe(MinecraftServer server, Report report) {
        report.addForOwnTests("dimensions with known villages", Villages.knownWorlds());
    }

    @Override
    public void disturb(ServerLevel level, LevelChunk chunk) {
        Villages.of(TestLevels.context(level, chunk.getPos()));
    }
}
