package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.together.ModState;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.fml.ModList;

/** Only switches for tests, for the run with all mods. Everything else belongs to players, who leave. */
final class HitzeState implements ModState {
    @Override
    public String mod() {
        return HitzeMod.ID;
    }

    @Override
    public void reset(MinecraftServer server) {
        TestClimate.fix(null);
        TestClimate.setDanger(0);
        OtherTemperatureMods.setInstalled(OtherTemperatureMods.find(ModList.get()::isLoaded));
    }

    @Override
    public void describe(MinecraftServer server, Report report) {
        report.add("temperature of a test", TestClimate.fixed());
        report.add("danger of a test", TestClimate.danger());
        report.add("other temperature mods", OtherTemperatureMods.isAnyInstalled());
    }

    @Override
    public void disturb(ServerLevel level, LevelChunk chunk) {
        TestClimate.fix(3f);
        TestClimate.setDanger(7);
        OtherTemperatureMods.setInstalled(List.of("cold_sweat"));
    }
}
