package io.github.astraljaeger.raureif.weite.platform;

import io.github.astraljaeger.raureif.together.ModState;
import io.github.astraljaeger.raureif.weite.domain.Factors;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/**
 * What is written down about the world, for the run with all mods. Not how long searches of this tick have taken, because that is
 * gone with the next one.
 */
final class WeiteState implements ModState {
    /** Of the world in which all tests run. It is there before the first of them. */
    @Nullable
    private WorldFactors own;

    @Override
    public String mod() {
        return WeiteMod.ID;
    }

    @Override
    public void reset(MinecraftServer server) {
        if (own == null) {
            own = WorldFactors.current();
        }
        WorldFactors.setCurrent(own);
        SearchLimit.forget(System::nanoTime);
    }

    @Override
    public void describe(MinecraftServer server, Report report) {
        report.add("factors of the world", WorldFactors.current().sizes());
    }

    @Override
    public void disturb(ServerLevel level, LevelChunk chunk) {
        WorldFactors.setCurrent(WorldFactors.open(
                level.getServer().getServerDirectory().resolve("raureif_weite_disturbed"),
                false,
                Factors.USUAL,
                List.of()));
    }
}
