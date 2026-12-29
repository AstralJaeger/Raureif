package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.IceCover;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/**
 * {@code /raureif water}: whether water freezes where the player stands, and what would help. For every player, like
 * {@link GrowthCommand}, so that nobody has to guess why a pump has stopped in winter.
 */
final class WaterCommand {
    private static final String PREFIX = "commands.raureif_wetter.water.";

    private WaterCommand() {}

    static LiteralArgumentBuilder<CommandSourceStack> create() {
        return Commands.literal("water").executes(context -> show(context.getSource()));
    }

    /** @return 0 if no water freezes here, 1 if only still water does, 2 if flowing water does too */
    private static int show(CommandSourceStack source) throws CommandSyntaxException {
        ClimateApi climate = ClimateApi.get();
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition().add(0, 0.2, 0));
        if (!level.hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()))) {
            throw BlockPosArgument.ERROR_NOT_LOADED.create(); // only possible with /execute
        }
        if (!WetterConfig.SNOW.getAsBoolean()) {
            return send(source, "switched_off", 0);
        }
        if (!climate.hasSeasons(level)) {
            return send(source, "no_seasons", 0);
        }
        if (!WaterIce.INSTANCE.isOn(level)) {
            return send(source, "other_mod", 0);
        }
        if (level.getBiome(pos).is(WaterIce.WATER_STAYS_LIQUID)) {
            return send(source, "biome", 0);
        }
        float temperature = WaterIce.INSTANCE.dayTemperature(level, pos);
        boolean still = IceCover.freezesStill(temperature);
        boolean flowing = WaterIce.INSTANCE.hasLongFrost(level, pos);
        int result = (still ? 1 : 0) + (flowing ? 1 : 0);
        send(source, "here", result, Math.round(temperature));
        send(source, "options", result, state(still), state(flowing));
        if (result == 0) {
            return send(source, "advice.warm", 0);
        }
        if (WaterIce.INSTANCE.isHeated(level, pos)) {
            return send(source, "advice.heated", 0);
        }
        if (climate.isSheltered(level, pos)) {
            return send(source, "advice.sheltered", 0);
        }
        return send(source, "advice.heat", result);
    }

    private static Component state(boolean freezes) {
        return Component.translatable(PREFIX + (freezes ? "freezes" : "liquid"));
    }

    private static int send(CommandSourceStack source, String key, int result, Object... arguments) {
        source.sendSuccess(() -> Component.translatable(PREFIX + key, arguments), false);
        return result;
    }
}
