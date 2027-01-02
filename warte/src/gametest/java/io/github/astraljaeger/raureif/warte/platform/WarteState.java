package io.github.astraljaeger.raureif.warte.platform;

import io.github.astraljaeger.raureif.together.ModState;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** Only what tests can switch. Everything else is in blocks. */
final class WarteState implements ModState {
    @Override
    public String mod() {
        return WarteMod.ID;
    }

    @Override
    public void reset(MinecraftServer server) {
        TestWeather.reset();
    }

    @Override
    public void describe(MinecraftServer server, Report report) {
        report.add("weather of a test", TestWeather.isFixed());
    }

    @Override
    public void disturb(ServerLevel level, LevelChunk chunk) {
        TestWeather.fix(List.of());
    }
}
