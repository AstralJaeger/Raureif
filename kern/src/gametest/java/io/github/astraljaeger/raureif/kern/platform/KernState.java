package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.domain.WorldCalendar;
import io.github.astraljaeger.raureif.together.ModState;
import io.github.astraljaeger.raureif.together.TestWorld;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** Date and conditions, for the run with all mods. */
final class KernState implements ModState {
    @Override
    public String mod() {
        return KernMod.ID;
    }

    @Override
    public void reset(MinecraftServer server) {
        OtherSeasonMods.setInstalled(List.of());
        TestConditions.WARM.reset();
        TestConditions.COLD.reset();
        CalendarData.of(server)
                .calendar()
                .moveTo(new WorldCalendar((long) TestWorld.day() * WorldCalendar.TICKS_PER_DAY)
                        .date(KernConfig.SEASON_LENGTH.getAsInt()));
        // They are asked again when all mods are ready.
        server.getAllLevels().forEach(level -> level.removeData(KernMod.DIMENSION_CONDITIONS));
    }

    @Override
    public void describe(MinecraftServer server, Report report) {
        report.add("other season mods", OtherSeasonMods.isAnyInstalled());
        report.add("date", CalendarData.of(server).calendar().day());
        // The others can come and go by themselves, so they belong to their mods.
        report.add(
                "conditions of tests",
                KernMod.CONDITIONS.active(server.overworld()).stream()
                        .filter(id -> id.getPath().startsWith("gametest"))
                        .toList());
    }

    @Override
    public void disturb(ServerLevel level, LevelChunk chunk) {
        CalendarData.of(level.getServer()).calendar().moveTo(new WorldCalendar(
                        (TestWorld.day() + 40L) * WorldCalendar.TICKS_PER_DAY)
                .date(KernConfig.SEASON_LENGTH.getAsInt()));
        TestConditions.WARM.behaviour = everywhere -> true;
        KernMod.CONDITIONS.tick(level.getServer().getAllLevels());
        OtherSeasonMods.setInstalled(List.of("sereneseasons"));
    }
}
