package io.github.astraljaeger.raureif.zeit.platform;

import io.github.astraljaeger.raureif.together.ModState;
import io.github.astraljaeger.raureif.together.TestWorld;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Honeycomb and what only tests switch, for the run with all mods. Not particles that a player still sees, because they are gone
 * with the player.
 */
final class ZeitState implements ModState {
    private static final Protections PROTECTIONS = AgingRules.INSTANCE.protections;

    @Override
    public String mod() {
        return ZeitMod.ID;
    }

    @Override
    public void reset(MinecraftServer server) {
        TestMachine.reset();
        AgingRules.setOtherMod(false);
        AgingRules.INSTANCE.protections = PROTECTIONS;
        Shown.INSTANCE.forget();
        for (ServerLevel level : server.getAllLevels()) {
            TestWorld.removeData(level, Honeycombs.TYPE);
        }
    }

    @Override
    public void describe(MinecraftServer server, Report report) {
        report.add("acid rain of a test", TestMachine.isAcid);
        report.add("protection of a test", TestMachine.isProtected);
        report.add("other mod for aging", AgingRules.hasOtherMod());
        report.add("usual protections", AgingRules.INSTANCE.protections == PROTECTIONS);
        List<String> chunks = TestWorld.loadedChunks(server.overworld()).stream()
                .filter(chunk -> chunk.hasData(Honeycombs.TYPE))
                .map(chunk -> chunk.getPos().toString())
                .toList();
        report.add("honeycomb", chunks);
    }

    @Override
    public void disturb(ServerLevel level, LevelChunk chunk) {
        TestMachine.isAcid = true;
        TestMachine.isProtected = true;
        AgingRules.setOtherMod(true);
        AgingRules.INSTANCE.protections = new Protections();
        BlockPos pos = chunk.getPos().getMiddleBlockPosition(100);
        Honeycombs.add(level, pos);
    }
}
