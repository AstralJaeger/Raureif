package io.github.astraljaeger.raureif.kern.platform;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.astraljaeger.raureif.kern.api.WaterReport;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/**
 * {@code /raureif water}: everything that the installed mods know about the water where the player stands. For every player,
 * so that nobody has to guess why a pump has stopped. It is here because the game would silently drop one of two commands
 * with the same name. Without a mod that has something to say, it does not exist.
 */
final class WaterCommand {
    /** Sorted by mod and name, because mods register in a different order each time. */
    private final Map<ResourceLocation, WaterReport> reports = new TreeMap<>(ResourceLocation::compareNamespaced);

    synchronized void register(ResourceLocation id, WaterReport report) {
        Objects.requireNonNull(report, "report");
        if (reports.putIfAbsent(id, report) != null) {
            throw new IllegalArgumentException("Water report already registered: " + id);
        }
    }

    synchronized boolean isEmpty() {
        return reports.isEmpty();
    }

    LiteralArgumentBuilder<CommandSourceStack> create() {
        return Commands.literal("water").executes(context -> show(context.getSource()));
    }

    /** @return the number of lines */
    private synchronized int show(CommandSourceStack source) throws CommandSyntaxException {
        ServerLevel level = source.getLevel();
        // A little higher, for players who stand on something such as a lily pad or farmland.
        BlockPos pos = BlockPos.containing(source.getPosition().add(0, 0.2, 0));
        if (!level.hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()))) {
            throw BlockPosArgument.ERROR_NOT_LOADED.create(); // only possible with /execute
        }
        int lines = 0;
        for (WaterReport report : reports.values()) {
            for (Component line : report.describe(level, pos)) {
                source.sendSuccess(() -> line, false);
                lines++;
            }
        }
        return lines;
    }
}
